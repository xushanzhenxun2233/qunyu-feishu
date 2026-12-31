# 群玉飞书 · Qunyu Feishu

> **2026 年最后一更（1.0.1，祝大家新年快乐）**：主力机精简版去掉每 60 秒 `am start` 的看门狗（修复自动跳前台），启动 / 开机不再自动申请 Root（修复每次打开弹「未授予 Root 权限」），Root 改为设置页手动开启的可选增强。

一套 Android 双机协同的**短信转发 + 远程控制**方案，由全功能版（旧机）与精简版（新机）组成：

- **旧机 · 全功能版（`qunyufly`，包名 `com.qunyu.feishu`）**：短信 / 来电 / 应用通知转发、规则引擎、多通道推送、Root 保活、企业微信 / 飞书 / 钉钉 / 邮件 / 局域网 HTTP 远控、远程发短信、自动解锁、截图、拍照、电量与充电控制、看门狗自修复。
- **新机 · 精简版（`qunyulite`，包名 `com.qunyu.feishu.lite`）**：只负责把本机消息转发到旧机 / 群通道，静态广播 + 通知监听按需唤醒，Root 后台白名单为**可选增强**（仅在设置页手动点击时才申请），无常驻服务、无前台服务、无 LSP、无看门狗，另含「远程控制旧手机」与验证码一键填充。
- **LSP 模块（`qykeep`，包名 `com.qunyu.feishu.keepalive`）**：开机自动解锁 SIM 卡 PIN、防冻结加固。
- **Magisk / KernelSU 脚本（`magisk/`）**：`qy_boot.sh`、`qy_keepalive.sh`（旧机保活哨兵）、`qy_remote_unlock.sh`（远程解锁），负责旧机的开机自启、保活哨兵与唤醒；精简版不使用任何 Magisk / KernelSU 脚本。

## 目录

```
qunyufly/      全功能版源码（AndroidManifest.xml / src / res / build.sh）
qunyulite/     精简版源码
qykeep/        LSP 模块源码
magisk/        Magisk 开机与看门狗脚本
01-截图-旧机全功能版/   真机界面截图（已对敏感信息打码）
02-截图-新机精简版/     真机界面截图
04-APK/                 编译好的三份 APK
05-源码/                与上述一致的脱敏源码副本
使用说明.md             完整安装、配置、指令与故障排查说明
```

## 编译

需要 JDK 17、Android SDK 33、Android build-tools（aapt2 / d8 / apksigner / zipalign）。
三个 `build.sh` 顶部的 `TOOLS` 指向本机工具链目录（可用环境变量 `QY_TOOLS` 覆盖），签名口令**不写在仓库里**，构建前自行设置：

```bash
export QY_TOOLS="/path/to/tools"      # 含 jdk17/ bt34/ plat33/
export KS_PASS="你的签名口令"
bash qunyufly/build.sh
bash qunyulite/build.sh
bash qykeep/build.sh
```

首次构建会生成各自的 `.jks` 签名文件（已被 `.gitignore` 排除）。

> Windows + Git Bash 注意：`aapt2.exe` 不认 Git Bash 的 `/c/...` 路径，也不认含中文的路径。
> 脚本内已用 `pwd -W` 处理路径分隔符；若仓库放在中文目录下，请把整个 `05-源码` 复制到纯英文路径下再构建。

## 隐私与安全

- 本仓库**不包含**任何个人邮箱、手机号、群机器人 Webhook Key、令牌、锁屏密码、SIM PIN、签名密钥或设备序列号。
- 锁屏密码 / SIM PIN **无默认值**（`GuardPrefs.DEFAULT_PIN` 为空串），需要在使用者自己的手机上设置，AES 加密存储且不回显明文。
- 所有截图中的群名、取件码、地址、局域网 IP、邮箱等均已做马赛克 + 高斯模糊处理。
- 若你曾使用过默认密码或公开过 Webhook，请自行在对应平台重置。

## 图标

- 启动器图标：插画（`res/mipmap-*/ic_launcher.png`，5 档密度 48/72/96/144/192）。
- 通知栏小图标：**纸飞机剪影**（`res/drawable-*/ic_stat_qy.png`，24/36/48/72/96），朝右上的纸飞机（Material send 旋转 30°），由系统按状态栏深浅着色。细线稿缩到 24dp 会淡到几乎看不见（不透明像素仅 0.3%），角色剪影在 24dp 下也辨认不出，最终用 24dp 下最清晰的纸飞机剪影（不透明像素约 30%）。

## 许可

仅供学习交流，使用前请确认遵守所在地区法律法规与运营商 / 平台服务条款。
