package com.qunyu.feishu.guard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Display;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** 直接使用 Camera2 API 打开前置摄像头拍照，返回 JPEG 字节 */
public class FrontCamera {
    public static String lastError = "";

    public static byte[] captureJpeg(Context ctx) {
        lastError = "";
        if (ctx.checkSelfPermission("android.permission.CAMERA") != 0) {
            Root.exec("pm grant com.qunyu.feishu android.permission.CAMERA");
        }
        CameraManager cm = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
        if (cm == null) {
            lastError = "无法获取 CameraManager";
            return null;
        }
        String frontId = null;
        int sensorOrientation = 0;
        try {
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics c = cm.getCameraCharacteristics(id);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
                    frontId = id;
                    Integer so = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
                    if (so != null) sensorOrientation = so;
                    break;
                }
            }
        } catch (Exception e) {
            lastError = "枚举摄像头失败: " + e.getMessage();
            return null;
        }
        if (frontId == null) {
            lastError = "未找到前置摄像头";
            return null;
        }

        final int sensorOri = sensorOrientation;
        HandlerThread thread = new HandlerThread("xg-camera");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        final CountDownLatch opened = new CountDownLatch(1);
        final CountDownLatch configured = new CountDownLatch(1);
        final CountDownLatch captured = new CountDownLatch(1);
        final AtomicReference<CameraDevice> deviceRef = new AtomicReference<CameraDevice>();
        final AtomicReference<ImageReader> readerRef = new AtomicReference<ImageReader>();
        final AtomicReference<ImageReader> previewRef = new AtomicReference<ImageReader>();
        final AtomicReference<android.hardware.camera2.CameraCaptureSession> sessionRef =
                new AtomicReference<android.hardware.camera2.CameraCaptureSession>();
        final AtomicReference<byte[]> jpegRef = new AtomicReference<byte[]>();
        final AtomicReference<String> errRef = new AtomicReference<String>("");
        final AtomicReference<Integer> orientRef = new AtomicReference<Integer>(0);
        byte[] result = null;

        try {
            final Size[] sizes = cm.getCameraCharacteristics(frontId)
                    .get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    .getOutputSizes(ImageFormat.JPEG);
            Size size = pickSize(sizes);
            ImageReader reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.JPEG, 2);
            readerRef.set(reader);
            // 预览流用于让 AE/AF 在正式拍照前收敛，避免刚打开相机就抓帧导致画面发黑
            ImageReader preview = ImageReader.newInstance(
                    Math.min(size.getWidth(), 640), Math.min(size.getHeight(), 480), ImageFormat.YUV_420_888, 2);
            previewRef.set(preview);
            preview.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    Image im = null;
                    try { im = r.acquireLatestImage(); } catch (Exception ignored) {}
                    finally { if (im != null) im.close(); }
                }
            }, handler);
            android.util.Range<Integer> aeRange = cm.getCameraCharacteristics(frontId)
                    .get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
            final int ev = (aeRange != null && aeRange.getUpper() != null)
                    ? Math.min(1, aeRange.getUpper()) : 0;
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    Image img = null;
                    try {
                        img = r.acquireLatestImage();
                        if (img == null) return;
                        ByteBuffer bb = img.getPlanes()[0].getBuffer();
                        byte[] bytes = new byte[bb.remaining()];
                        bb.get(bytes);
                        jpegRef.set(bytes);
                    } catch (Exception e) {
                        errRef.set("读取图像失败: " + e.getMessage());
                    } finally {
                        if (img != null) img.close();
                        captured.countDown();
                    }
                }
            }, handler);

            cm.openCamera(frontId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    deviceRef.set(camera);
                    opened.countDown();
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    errRef.set("摄像头断开");
                    opened.countDown();
                    configured.countDown();
                    captured.countDown();
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    errRef.set("摄像头打开失败(code=" + error + ")");
                    opened.countDown();
                    configured.countDown();
                    captured.countDown();
                }
            }, handler);

            if (!opened.await(8, TimeUnit.SECONDS) || deviceRef.get() == null) {
                lastError = errRef.get().isEmpty() ? "打开前置摄像头超时" : errRef.get();
                return null;
            }
            final CameraDevice device = deviceRef.get();
            device.createCaptureSession(Arrays.asList(preview.getSurface(), reader.getSurface()),
                    new android.hardware.camera2.CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(android.hardware.camera2.CameraCaptureSession session) {
                            sessionRef.set(session);
                            try {
                                // 先开 0.9 秒预览让自动曝光 / 对焦收敛，再发正式拍照请求
                                CaptureRequest.Builder prev = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                                prev.addTarget(preview.getSurface());
                                prev.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                if (ev > 0) prev.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, ev);
                                session.setRepeatingRequest(prev.build(), null, handler);
                                handler.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        try {
                                            CaptureRequest.Builder req = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                            req.addTarget(reader.getSurface());
                                            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                            if (ev > 0) req.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, ev);
                                            int rot = 0;
                                            try {
                                                Display d = ((WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
                                                rot = d.getRotation() * 90;
                                            } catch (Exception ignored) {
                                            }
                                            int orient = (sensorOri - rot + 360) % 360;
                                            orientRef.set(orient);
                                            req.set(CaptureRequest.JPEG_ORIENTATION, orient);
                                            session.capture(req.build(), null, handler);
                                        } catch (Exception e) {
                                            errRef.set("拍照请求失败: " + e.getMessage());
                                            captured.countDown();
                                        }
                                    }
                                }, 900);
                            } catch (Exception e) {
                                errRef.set("预览请求失败: " + e.getMessage());
                                captured.countDown();
                            }
                            configured.countDown();
                        }

                        @Override
                        public void onConfigureFailed(android.hardware.camera2.CameraCaptureSession session) {
                            errRef.set("相机会话配置失败");
                            configured.countDown();
                            captured.countDown();
                        }
                    }, handler);

            if (!configured.await(8, TimeUnit.SECONDS)) {
                lastError = errRef.get().isEmpty() ? "相机会话超时" : errRef.get();
                return null;
            }
            if (!captured.await(12, TimeUnit.SECONDS)) {
                lastError = errRef.get().isEmpty() ? "等待照片超时" : errRef.get();
                return null;
            }
            result = jpegRef.get();
            if (result == null || result.length < 1000) {
                lastError = errRef.get().isEmpty() ? "未获取到图像数据" : errRef.get();
                return null;
            }
            // 压缩转发时会丢失 EXIF 旋转标记，必须把方向直接烘焙进像素，否则企微里会歪 90 度
            result = rotateJpeg(result, orientRef.get());
        } catch (Exception e) {
            lastError = "拍照异常: " + e.getMessage();
        } finally {
            if (sessionRef.get() != null) try { sessionRef.get().close(); } catch (Exception ignored) {}
            if (deviceRef.get() != null) try { deviceRef.get().close(); } catch (Exception ignored) {}
            if (readerRef.get() != null) try { readerRef.get().close(); } catch (Exception ignored) {}
            if (previewRef.get() != null) try { previewRef.get().close(); } catch (Exception ignored) {}
            handler.post(new Runnable() {
                @Override
                public void run() {
                    thread.quitSafely();
                }
            });
        }
        return result;
    }

    /** 按角度把像素真正旋转后重新编码为 JPEG（不依赖 EXIF） */
    private static byte[] rotateJpeg(byte[] src, int degrees) {
        if (src == null || degrees == 0 || degrees % 360 == 0) return src;
        Bitmap bmp = BitmapFactory.decodeByteArray(src, 0, src.length);
        if (bmp == null) return src;
        try {
            Matrix m = new Matrix();
            m.postRotate(degrees);
            Bitmap rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            if (rotated == bmp) return src;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            rotated.compress(Bitmap.CompressFormat.JPEG, 92, bos);
            return bos.toByteArray();
        } catch (Exception e) {
            return src;
        } finally {
            bmp.recycle();
        }
    }

    private static Size pickSize(Size[] sizes) {
        if (sizes == null || sizes.length == 0) return new Size(1280, 720);
        Size best = sizes[0];
        for (Size s : sizes) {
            long a = (long) s.getWidth() * s.getHeight();
            long b = (long) best.getWidth() * best.getHeight();
            if (a > b && a <= 3840L * 2160L) best = s;
        }
        return best;
    }
}
