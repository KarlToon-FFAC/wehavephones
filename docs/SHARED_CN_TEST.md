# 国服共享目录实验

基线 201ca9015dd3640f87cb112ceb37650c72bf9c50。仅用于官方战网 ARM64 对照，非 243 修复。保持上游运行时和国服官方安装器，不修改认证。

1. 安装 debug APK（独立 com.wehavephones.dev），首次 Setup 选择 China，安装容器和国服战网。不要点击游戏 Install/Import。
2. 退出竖屏魔兽和 WeHavePhones 的战网/游戏。备份原游戏 WTF、Interface。Setup 点「共享现有国服魔兽（不复制）」，输入现有根目录的 Android 绝对路径（包含 Data、.build.info、_forever_）。要求国服 active wowf 记录和 ARM64 exe；使用 W:，冲突拒绝。
3. Open Battle.net，登录自己的国服账户，选择无限服，Locate the game → W:\。若要求大量下载，取消；官方战网可以写入共享目录，禁止战网卸载，勿同时运行两套启动器。不要复制文件。
4. 官方 Play 后验证实际 ARM64 程序及游戏版本。错误 243 时正常退出，收集共享目录 _forever_/Logs/Connection.log（先脱敏）；成功则验证角色选择和进世界。WHP 自动 Play 要求 Agent 已登记 wowf W:，不自动改 Agent 数据库；启动器的 Agent 安装/更新/修复/卸载均被阻止。
5. 解除共享只移除本容器 W: 映射及标记，不删除文件；不清理官方战网历史安装记录。禁止官方战网卸载。上游可能修改游戏设置/插件，先备份。

局限：官方战网自身需要额外空间，可能补下载，非只读挂载；国服登录、官方 Locate 与 Android 存储权限需要实机验证。APK 使用 CI debug 签名，跨构建签名未保证一致；勿卸载原竖屏版。若未完成 Actions，请先在 fork 的 Actions 页面启用工作流。
