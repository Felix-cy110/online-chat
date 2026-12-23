# 在线交流系统

根据《Java Web 程序设计》在线交流系统案例实现，使用 Java 8、Servlet/JSP、Tomcat 8.5/9 和 Microsoft Access 数据库。项目不依赖 Maven，适合在 IntelliJ IDEA 中按普通 Java Web 项目导入和运行。Access 数据文件为 `WEB-INF/data/school.mdb`，数据表为 `T_CUSTOMER(ACCOUNT, PASSWORD, CNAME)`。

## 功能

- 使用账号和密码登录，登录失败时显示提示
- 注册新账号，账号重复时显示提示
- 登录成功后进入公共聊天室，未登录访问聊天页面会跳回登录页
- 桌面聊天室铺满窗口，右上角可以收起或展开在线成员栏。头像使用姓名的前两个字，颜色按账号固定
- 自己的消息为浅蓝色，其他人的为浅灰色；同一人五分钟内的连续消息共用头像。回车发送，Shift + Enter 换行
- 首次显示最新 20 条聊天记录，向上滚到顶部按游标加载更早的 20 条，包含上下线消息
- 每 10 秒增量获取新消息并刷新在线名单。翻看历史记录时保持阅读位置，点击新消息提示可回到底部
- 输入 @ 后可按姓名或账号查找所有已注册成员，也可选择「全体成员」。用鼠标或上下键和回车选人，Esc 关闭列表。点击聊天记录或在线名单中的蓝色姓名也能插入 @姓名
- 显示用户上线、下线提示，退出登录或 session 过期后从在线名单移除
- 同一账号不允许同时重复登录
- 所有用户输入在页面输出时进行 HTML 转义

## 运行要求

- JDK 8
- IntelliJ IDEA Ultimate（或可配置 Java Web artifact 的 IDE）
- Apache Tomcat 8.5 或 9
- 项目已附带 UCanAccess JDBC 驱动及其依赖 jar，用于在 macOS/Windows 上通过 JDBC 读写 Access `.mdb` 文件

项目不需要 Maven。项目已经包含 UCanAccess 及其依赖 jar。打开项目后，将 Project SDK 和语言级别设为 JDK 8，将 `src` 标记为 Sources Root，将 `web` 配置为 Web Resource Directory，并创建 Web Application: Exploded artifact。运行配置选择 Tomcat 8.5 或 9，部署该 exploded artifact。第一次启动时会创建 Access 格式的 `WEB-INF/data/school.mdb`，建立 `T_CUSTOMER` 表并写入演示账号。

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
  dao/       JDBC 用户查询
  model/     用户和聊天消息
  service/   应用级在线用户及消息状态
  web/       Servlet、Filter 和生命周期监听器
web/
  loginForm.jsp  登录页
  chatForm.jsp   聊天页
  msgs.jsp       消息分页及在线用户视图
  assets/history.js  上翻加载历史和增量刷新
  WEB-INF/web.xml
```

## 说明

演示账号密码保存在本地 Access 数据库中，适用于课程练习。正式环境应改用密码哈希和更严格的账号管理。消息保存在应用内存中，最多保留最近 300 条，Tomcat 重启后会清空。UCanAccess 相关许可文本位于 `web/WEB-INF/licenses/`。
