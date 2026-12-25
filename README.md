# 在线交流系统

根据《Java Web 程序设计》在线交流系统案例实现，使用 Java 8、Servlet/JSP、Tomcat 8.5/9 和 Microsoft Access 数据库。项目不依赖 Maven，适合在 IntelliJ IDEA 中按普通 Java Web 项目导入和运行。

## 功能

- 使用账号和密码登录，登录失败时显示提示
- 注册新账号，账号重复时显示提示
- 登录成功后进入公共聊天室，未登录访问聊天页面会跳回登录页
- 桌面聊天室铺满窗口，右上角可以收起或展开在线成员栏。头像使用姓名的前两个字，颜色按账号固定
- 点击右上角头像编辑姓名、简介、部门、手机号和邮箱。修改密码需填写当前密码并确认新密码（6–40 个字符），不修改时留空
- 悬停聊天头像或在线成员头像可预览名片，点击固定，按 Esc 或点击外部关闭。仅点击姓名才会插入 @。名片对所有登录成员可见，未填写的部门和联系方式不显示
- 自己的消息为浅蓝色，其他人的为浅灰色；同一人五分钟内的连续消息共用头像。回车发送，Shift + Enter 换行
- 聊天记录写入 Access，重新登录或重启后仍可查看。首次显示最新 20 条，向上滚到顶部按消息编号加载更早的 20 条。上下线提示只临时显示，不写入数据库、不占分页名额
- 每 10 秒增量获取新消息并刷新在线名单。翻看历史记录时保持阅读位置，点击新消息提示可回到底部
- 鼠标移到消息气泡上，右侧可选择点赞或回复。再次点击点赞按钮或点赞名单可取消自己的赞。回复时输入框上方显示引用，点 × 或按 Esc 取消引用并保留草稿
- 输入 @ 后可按姓名或账号查找所有已注册成员，也可选择「全体成员」。用鼠标或上下键和回车选人，Esc 关闭列表。点击聊天记录或在线名单中的蓝色姓名也能插入 @姓名
- 在输入框粘贴图片或文件（⌘+V / Ctrl+V），也可拖入聊天窗口或点击回形针多选。浏览器未提供剪贴板文件时请用拖拽或选择文件。确认预览后按 Enter 或点击发送；每个附件单独一条，输入的说明随第一个附件发送
- 每个文件最多 1 GB（1,073,741,824 字节）。按 5 MB 分块依次传输，上传时可以继续发文字、查看进度或取消，失败可重新上传。请勿在上传期间刷新、关闭页面或退出登录
- PNG、JPEG、GIF 在服务端生成缩略图，点击可查看、下载原图。超过 32 MB、4000 万像素、任一边超过 16000 像素或无法解码的图片作为普通文件下载
- 显示用户上线、下线提示，退出登录或 session 过期后从在线名单移除
- 同一账号不允许同时重复登录
- 所有用户输入在页面输出时进行 HTML 转义

## 本地快速启动

在项目根目录执行 `make dev-gui`，自动编译 Java、部署网页并在前台启动 Tomcat。启动后访问 http://localhost:8080/online-chat/ ，按 Ctrl+C 停止。

默认使用本机 `/tmp/online-chat-run` 下的 JDK 8 和 Tomcat。安装位置不同时可执行 `make dev-gui JDK8_HOME=/path/to/jdk8 TOMCAT_HOME=/path/to/tomcat`。

## 运行要求

- JDK 8
- IntelliJ IDEA Ultimate（或可配置 Java Web artifact 的 IDE）
- Apache Tomcat 8.5 或 9
- 项目已附带 UCanAccess JDBC 驱动及其依赖 jar，用于在 macOS/Windows 上通过 JDBC 读写 Access `.mdb` 文件

项目不需要 Maven。项目已经包含 UCanAccess 及其依赖 jar。打开项目后，将 Project SDK 和语言级别设为 JDK 8，将 `src` 标记为 Sources Root，将 `web` 配置为 Web Resource Directory，并创建 Web Application: Exploded artifact。运行配置选择 Tomcat 8.5 或 9，部署该 exploded artifact。

## 数据保存

运行库默认位于启动 Tomcat 的用户主目录下的 `.online-chat/school.mdb`，也可以通过 JVM 参数 `-Donlinechat.dataDir=/绝对路径/数据目录` 指定独立目录。首次启动时，程序会把部署目录中的 `WEB-INF/data/school.mdb` 复制到运行目录，保留已有账号；若没有模板则创建空库。已有运行库不会被模板覆盖。旧版本升级前如需重新部署，请先备份旧部署中的数据库并将其复制到运行目录。

- `T_CUSTOMER` 保存账号、密码和姓名；`T_MESSAGE` 保存消息编号、发送账号、发送时的姓名、正文和时间。
- 启动时自动补建 `T_PROFILE`，按账号保存简介、部门、手机号和邮箱。重新加载聊天记录时显示当前姓名，原始消息和引用不改写。
- 启动时自动补建 `T_MESSAGE_REPLY`（回复与原消息的编号）和 `T_MESSAGE_LIKE`（消息编号、点赞账号和姓名）。旧消息也可以回复和点赞，临时的上下线提示除外。
- `T_ATTACHMENT` 按消息编号关联原文件名、大小、类型和存储编号；文件放在运行库旁的 `uploads/images` 和 `uploads/files`，未完成的上传位于 `uploads/pending`。仅登录用户可以查看公共聊天室的附件。1 GB 是单文件上限，请留意磁盘剩余空间。
- 每个运行库仅供一个 Tomcat 实例使用。备份时请先关闭服务，再一起复制运行库与 `uploads` 目录。请勿将实际账号、消息或附件提交到公开仓库。

打开应用根路径后登录：

| 账号 | 密码 | 显示名 |
| --- | --- | --- |
| 0001 | 123456 | 李方 |
| 0002 | 123456 | 王伟 |
| chenyang | 123456 | 陈阳 |
| likuankuan | 123456 | 李宽宽 |
| ruchengguang | 123456 | 茹程广 |
| wanghuijie | 123456 | 王挥杰 |

## 目录说明

```text
src/cn/onlinechat/
  dao/       JDBC 用户查询、消息写入与分页
  model/     用户和聊天消息
  service/   应用级在线用户及消息状态
  web/       Servlet、Filter 和生命周期监听器
web/
  loginForm.jsp  登录页
  chatForm.jsp   聊天页
  profile.jsp    个人资料与密码修改
  assets/profile.js  聊天成员名片
  msgs.jsp       消息分页及在线用户视图
  assets/history.js  上翻加载历史和增量刷新
  assets/attachments.js  粘贴、拖拽、附件预览和上传队列
  WEB-INF/web.xml
```

## 说明

演示账号密码保存在本地 Access 数据库中，适用于课程练习。正式环境应改用密码哈希和更严格的账号管理。UCanAccess 相关许可文本位于 `web/WEB-INF/licenses/`。
