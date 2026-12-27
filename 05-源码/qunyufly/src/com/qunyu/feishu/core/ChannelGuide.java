package com.qunyu.feishu.core;

/**
 * 各转发通道的配置教程：明确每个字段「去哪里找」。
 * 纯文本，按【小节】+ 编号步骤排版，供教程页直接展示。
 */
public final class ChannelGuide {

    private ChannelGuide() {}

    public static String title(String type) {
        return ChannelSpec.label(type) + " · 配置教程";
    }

    public static String guide(String type) {
        if ("FEISHU".equals(type)) return feishu();
        if ("DINGTALK".equals(type)) return dingtalk();
        if ("WECOM".equals(type)) return wecom();
        if ("EMAIL".equals(type)) return email();
        if ("WEBHOOK".equals(type)) return webhook();
        if ("BARK".equals(type)) return bark();
        if ("TELEGRAM".equals(type)) return telegram();
        if ("SMS".equals(type)) return sms();
        if ("QYLINK".equals(type)) return qylink();
        return "暂无该通道的教程。";
    }

    private static String feishu() {
        return "【需要找什么】\n"
                + "① Webhook 地址　② 签名校验密钥（可选）\n\n"
                + "【去哪找】\n"
                + "1. 用电脑版飞书打开要收消息的群（建议先建一个只有自己的群）；手机端部分版本没有自定义机器人入口。\n"
                + "2. 点群右上角「…」→「设置」→「群机器人」→「添加机器人」→ 选「自定义机器人」。\n"
                + "3. 名称随意（如 群玉飞书），点「添加」；随后页面会给出一串 Webhook 地址：\n"
                + "   https://open.feishu.cn/open-apis/bot/v2/hook/xxxxxxxx\n"
                + "   复制整段，粘贴到本页「Webhook 地址」。\n"
                + "4. 想要更安全，在同一页面勾选「签名校验」，复制下方的密钥，填到「签名校验密钥」；没开启就留空。\n"
                + "5. 点「保存并发送测试」，群里出现「群玉飞书 · 测试消息」就成功了。\n\n"
                + "【常见坑】\n"
                + "· 安全设置若选了「自定义关键词」，请把关键词设为「群玉飞书」，否则消息会被飞书拒绝；选了 IP 白名单则手机网络变化后会失败。\n"
                + "· 地址里的 hook/ 后面那串是机器人标识，等同于密钥，不要发到公开场合。\n"
                + "· 测试提示 code 19021 / sign match fail，说明填了密钥但机器人没开签名，或密钥复制错了。";
    }

    private static String dingtalk() {
        return "【需要找什么】\n"
                + "① Webhook 地址（或 access_token）　② 加签密钥 SEC…（可选）\n\n"
                + "【去哪找】\n"
                + "1. 用钉钉（电脑端最方便）打开要收消息的群 → 右上角「群设置」→「智能群助手」→「添加机器人」→ 选「自定义」→「添加」。\n"
                + "2. 填机器人名字；「安全设置」三选一，推荐勾「加签」，页面会给出一串 SEC 开头的密钥，复制填到本页「加签密钥」。\n"
                + "   如果改选「自定义关键词」，请填「群玉飞书」，本页密钥留空。\n"
                + "3. 完成后复制 Webhook 地址：\n"
                + "   https://oapi.dingtalk.com/robot/send?access_token=xxxxxxxx\n"
                + "   整段粘贴到「Webhook 地址」即可；也可以只填 access_token= 后面那串 token。\n"
                + "4. 点「保存并发送测试」，群里收到测试消息即成功。\n\n"
                + "【常见坑】\n"
                + "· 加签密钥只在创建时完整显示一次，忘了就回机器人设置里重新生成或新建机器人。\n"
                + "· 提示 310000「robot send signature is invalid」：开了加签但本页没填 SEC 密钥，或密钥不对。\n"
                + "· 提示关键词不匹配：机器人设了自定义关键词，但转发标题里不含该词。";
    }

    private static String wecom() {
        return "【开始前准备】\n"
                + "· 需要手机已安装「企业微信」（个人微信不行），并且能进入一个「企业内部群」；建议自己新建一个只有自己的群（如「群玉飞书通知」），避免打扰同事。\n"
                + "· 群机器人只在企业内部群里提供；和微信互通的外部群没有「群机器人」入口。\n\n"
                + "【第 1 步 · 在企业微信里添加群机器人】\n"
                + "1. 打开手机企业微信（电脑端也可以），进入要接收转发消息的内部群。\n"
                + "2. 点群右上角「…」→「群机器人」→「添加机器人」→「新创建一个机器人」。\n"
                + "   （电脑端：打开群聊 → 右上角「…」→ 添加群机器人 → 新创建一个机器人）\n"
                + "3. 机器人名称随意（如 群玉飞书），点「添加」。\n"
                + "4. 页面会显示该机器人的 Webhook 地址，形如：\n"
                + "   https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx\n"
                + "   点「复制」复制整段地址（key= 后面那串就是凭证，等同于密码，不要发给别人）。\n\n"
                + "【第 2 步 · 在群玉飞书里添加企业微信通道】\n"
                + "1. 打开群玉飞书 → 底部「设置」→「转发通道」→「添加转发通道」。\n"
                + "2. 「通道类型」选「企业微信机器人」。\n"
                + "3. 「Webhook 地址」粘贴刚才复制的整段 https://qyapi.weixin.qq.com/... 地址。\n"
                + "4. 「消息格式」：纯文本（默认，标题+内容）或 Markdown（标题显示为小标题，更醒目）。\n"
                + "5. 「通道名称」可留空（默认叫 企业微信机器人），也可填「企微通知」方便区分。\n"
                + "6. 保持「启用这个通道」打开，点「保存并发送测试」。\n"
                + "7. 企业微信群里收到「群玉飞书 · 测试消息」即配置成功；失败会提示具体原因（见下方排查）。\n\n"
                + "【第 3 步 · 新建转发规则，把消息发到企业微信】\n"
                + "1. 回到首页点「新建规则」（或底部「规则」页 → 新建）。\n"
                + "2. 「规则名称」如：短信转发到企业微信。\n"
                + "3. 「来源类型」选：短信（只转短信）/ 来电 / 应用通知 / 全部（第一次可先选「全部」或「短信」）。\n"
                + "4. 「匹配字段」「匹配方式」：先选「全部转发 / 不限」即可；只想转验证码可设「内容 包含 验证码」。\n"
                + "5. 「转发通道（可多选）」：勾选刚才添加的「企业微信机器人 · 企微」。\n"
                + "6. 「标题模板」「内容模板」留空使用默认模板（可用 {from} {content} {time} {device} 等变量）。\n"
                + "7. 点「创建规则」。\n\n"
                + "【第 4 步 · 验证是否生效】\n"
                + "· 用另一台手机给本机发一条短信，或让对方给本机打个电话，企业微信群应收到转发消息。\n"
                + "· 也可以在底部「记录」页查看每条转发的结果（成功 / 失败原因）。\n\n"
                + "【常见坑】\n"
                + "· 找不到「群机器人」：所在群是外部群（含个人微信的群），请改用企业内部群。\n"
                + "· 提示 93000 invalid webhook url / 404：地址复制不完整或多了空格，重新复制整段地址。\n"
                + "· 提示 45009 / 频率限制：企业微信机器人每分钟最多约 20 条消息，转发量大时用规则关键词过滤或减少来源。\n"
                + "· 提示 40008 / 消息格式错误：把「消息格式」切回「纯文本」再点测试。\n"
                + "· key 泄露 = 别人也能往群里发消息：不要外传；泄露后在机器人设置里重新生成 Webhook 地址，并回到本应用更新通道。";
    }

    private static String email() {
        return "【需要找什么】\n"
                + "① SMTP 服务器与端口　② 发件账号　③「授权码」（不是邮箱登录密码）\n\n"
                + "【QQ 邮箱（推荐，远控也用它）】\n"
                + "1. 电脑浏览器登录 mail.qq.com →「设置」→「账户」→ 找到「POP3/IMAP/SMTP/Exchange/CardDAV 服务」。\n"
                + "2. 开启「IMAP/SMTP 服务」，按提示用绑定手机发短信验证，得到 16 位授权码（只显示一次，立刻复制）。\n"
                + "3. 本页填：SMTP 服务器 smtp.qq.com、端口 465、加密方式 SSL、发件账号填完整邮箱地址、密码/授权码填这 16 位。\n\n"
                + "【其他常见邮箱】\n"
                + "· 163 / 126 邮箱：设置 → POP3/SMTP/IMAP → 开启 SMTP 服务 → 生成「客户端授权密码」；服务器 smtp.163.com / smtp.126.com，端口 465，SSL。\n"
                + "· Gmail：smtp.gmail.com，端口 465（SSL）或 587（STARTTLS）；需先开启两步验证，再到 Google 账户生成「应用专用密码」。\n"
                + "· Outlook / Microsoft 365：smtp.office365.com（个人版 smtp-mail.outlook.com），端口 587，加密方式选 STARTTLS。\n"
                + "· 阿里企业邮箱：smtp.qiye.aliyun.com，端口 465，SSL。\n"
                + "· 企业自建邮箱：问管理员要 SMTP 地址、端口和是否 STARTTLS；「不加密」仅限内网可信环境。\n\n"
                + "【怎么填】\n"
                + "· 收件人：接收转发邮件的地址，多个用逗号分隔。\n"
                + "· 发件人地址：一般留空（与发件账号相同）；邮件主题模板可填 [群玉飞书] {title}。\n"
                + "· 点「保存并发送测试」，收件箱收到测试邮件即成功。\n\n"
                + "【常见坑】\n"
                + "· 535 Login Fail / authentication failed：填了登录密码而不是授权码，或没开启 SMTP 服务。\n"
                + "· 465 端口必须选 SSL，587 端口通常要选 STARTTLS，选错会连接超时。";
    }

    private static String webhook() {
        return "【需要找什么】\n"
                + "① 你自己的 HTTP 接口地址（自建服务、Server酱类服务、自动化平台的入站 Webhook 等）；不需要申请密钥，除非你的服务自己要求，写到「请求头」里即可。\n\n"
                + "【怎么填】\n"
                + "1. 请求地址：填完整 URL，需以 http:// 或 https:// 开头。\n"
                + "2. 请求方法：默认 POST。选 GET 时，本应用会自动在地址后拼 ?title=…&content=…&from=…（URL 编码）。\n"
                + "3. 请求头：每行一条，如\n"
                + "   Content-Type: application/json\n"
                + "   Authorization: Bearer 你的令牌\n"
                + "4. 请求体模板（POST）：可用变量\n"
                + "   {title} {content} {from} {time}\n"
                + "   {title_json} {content_json} {from_json}（已做 JSON 转义，放进 JSON 字符串里用它）\n"
                + "   默认模板：{\"title\":\"{title_json}\",\"content\":\"{content_json}\",\"from\":\"{from_json}\",\"time\":\"{time}\"}\n"
                + "5. 点「保存并发送测试」，你的服务收到请求即成功。\n\n"
                + "【常见坑】\n"
                + "· 服务返回 200 但业务码非 0 也会判为失败；本应用会解析常见返回的 code / errcode / ok 字段。\n"
                + "· 本机自测时，模拟器可用 10.0.2.2 代指电脑；真机要用电脑的局域网 IP，并确保手机与电脑同一网段。\n"
                + "· 若对接的服务要求固定格式（如 form 表单），改「请求头」为 Content-Type: application/x-www-form-urlencoded 并改写请求体模板。";
    }

    private static String bark() {
        return "【需要找什么】\n"
                + "① 设备 Key（Bark App 首页给你的一串字符）\n\n"
                + "【去哪找】\n"
                + "1. 在 iPhone 的 App Store 安装「Bark」（免费开源），打开后允许通知权限。\n"
                + "2. App 首页会显示你的专属推送地址，形如：\n"
                + "   https://api.day.app/AbCdEfGhIjK123/这里填标题/这里填内容\n"
                + "   中间那一段（AbCdEfGhIjK123）就是设备 Key，复制它填到本页「设备 Key」。\n"
                + "   也可以点地址直接「复制推送地址」，粘贴到备忘录里取出中间那段。\n"
                + "3. 服务器地址保持默认 https://api.day.app；自建 Bark 服务端才改成自己的域名。\n"
                + "4. 分组可填「群玉飞书」（默认），便于在 iPhone 通知中心按组归类。\n"
                + "5. 点「保存并发送测试」，iPhone 弹出测试通知即成功。\n\n"
                + "【常见坑】\n"
                + "· 本应用走的是官方 /push 接口并用 device_key 指定设备，只填 Key 即可，不用把整条 URL 粘进来。\n"
                + "· 收不到时先确认 Bark 的通知权限、后台推送权限与网络；换设备后 Key 会变，需要重新填写。\n"
                + "· Bark 只支持 iOS；安卓可改用飞书 / 钉钉 / 企微 / Webhook 通道。";
    }

    private static String telegram() {
        return "【需要找什么】\n"
                + "① Bot Token　② Chat ID　③ 可连通 api.telegram.org 的网络或反代地址\n\n"
                + "【Token 在哪】\n"
                + "1. 在 Telegram 搜索 @BotFather（带蓝色认证标），发送 /newbot。\n"
                + "2. 按提示先发机器人显示名，再发以 bot 结尾的用户名（如 qunyu_notify_bot）。\n"
                + "3. 创建成功后 BotFather 会回一段「Use this token to access the HTTP API:」下面的字符串，形如\n"
                + "   123456789:AAHxxxxxxxxxxxxxxxxxxxxx\n"
                + "   复制整段填到本页「Bot Token」。事后也能用 /token 重新查看。\n\n"
                + "【Chat ID 在哪】\n"
                + "1. 先用自己的 Telegram 账号给新机器人发一条 /start（不发消息机器人无法主动给你发）。\n"
                + "2. 浏览器打开（把 <token> 换成上面那串）：\n"
                + "   https://api.telegram.org/bot<token>/getUpdates\n"
                + "3. 在返回的 JSON 里找 \"chat\":{\"id\":123456789}，这个数字就是 Chat ID；把机器人拉进群后同样查一次，群 ID 一般是负数（-100…）。\n"
                + "   也可以给 @userinfobot 发消息查个人 ID。\n\n"
                + "【国内网络怎么用】\n"
                + "· 若无法直连 api.telegram.org，把自建或可信的反代地址填到「API 地址」，本应用会拼成 <反代>/bot<token>/sendMessage。\n"
                + "· 也可以直接把完整的 sendMessage 地址（以 http 开头）填进「Bot Token」框，此时会原样使用该地址。\n"
                + "· 点「保存并发送测试」，机器人给你发来测试消息即成功。\n\n"
                + "【常见坑】\n"
                + "· 401 Unauthorized：Token 复制不完整或已被 @BotFather 用 /revoke 重置。\n"
                + "· 400 chat not found：没给机器人发过 /start，或 Chat ID 填错（群 ID 要带负号）。";
    }

    private static String qylink() {
        return "【需要找什么】\n"
                + "① 另一台手机的号码　② 那边也装了群玉飞书（备用机全功能版，或主力机轻量版）\n\n"
                + "【怎么配对】\n"
                + "1. 在两台手机各添加一个「设备互传」通道，对端手机号互相填对方的号码。\n"
                + "2. 两边都新建一条规则，来源选「全部」，通道勾选刚添加的互传通道。\n"
                + "3. 号码用于校验身份：只有对端号码发来的互传短信才会被接受，避免伪造。\n\n"
                + "【互传内容】\n"
                + "· 仅短信：只同步短信（最省短信条数）。\n"
                + "· 短信 + 来电：再同步来电提醒。\n"
                + "· 全部（含通知）：连应用通知也一起过去，条数多、费用高。\n"
                + "· 备用机收到互传短信后会自动识别验证码，弹出「一键填充」通知与悬浮气泡。\n\n"
                + "【常见坑】\n"
                + "· 走短信承载，不需要同一 WiFi、不需要公网服务器，但会按普通短信计费。\n"
                + "· 两边都要授予「发送短信」权限，且要有可用 SIM 卡；无卡设备请改用其它网络通道。\n"
                + "· 互传消息不会再次回发互传通道（防环路），但可以继续转发到飞书等其它通道。\n"
                + "· 点「保存并发送测试」会真的给对端发一条互传测试短信。";
    }

    private static String sms() {
        return "【需要找什么】\n"
                + "不需要任何 Token 或密钥，只需要接收转发内容的手机号，以及本机可用的 SIM 卡。\n\n"
                + "【怎么填】\n"
                + "1. 目标号码：填接收短信的手机号，如 13800138000；多个号码用逗号分隔。\n"
                + "   也可填 {from} 表示转发给原发件号码，或与其它号码混填。\n"
                + "2. 发送卡槽：默认「自动」；双卡时可指定卡槽 1 / 卡槽 2 发出。\n"
                + "3. 点「保存并发送测试」，目标号码收到测试短信即成功。\n\n"
                + "【常见坑】\n"
                + "· 需要「发送短信」权限；Root 一键授权并修复可自动补齐。\n"
                + "· 转发内容会按运营商标准计为普通短信并可能产生费用；长内容会被拆成多条。\n"
                + "· 无 SIM 卡的模拟器、平板、WiFi 版设备无法使用此通道，建议改用飞书 / Webhook。";
    }
}
