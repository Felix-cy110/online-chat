# 在线交流系统

根据《Java Web 程序设计》在线交流系统案例实现，使用 Java 8、Servlet/JSP 和 Tomcat 8.5/9。项目不依赖 Maven，适合在 IntelliJ IDEA 中按普通 Java Web 项目导入和运行。图片中的数据库为 Access，本项目改用内置 H2 JDBC 数据库，用户表仍为 `T_CUSTOMER(ACCOUNT, PASSWORD, CNAME)`。

## 功能

- 使用账号和密码登录，登录失败时显示提示
- 登录成功后进入公共聊天室，未登录访问聊天页面会跳回登录页
- 发送的消息会显示给所有在线用户，聊天消息和在线名单每 10 秒刷新
- 显示用户上线、下线提示，退出登录或 session 过期后从在线名单移除
- 同一账号不允许同时重复登录
- 所有用户输入在页面输出时进行 HTML 转义

## 运行要求

- JDK 8
- IntelliJ IDEA Ultimate（或可配置 Java Web artifact 的 IDE）
- Apache Tomcat 8.5 或 9
- H2 JDBC 驱动 `h2-2.1.214.jar`，放在 `src/main/webapp/WEB-INF/lib/`

项目不需要 Maven。项目已经包含 H2 驱动 jar。打开项目后，将 Project SDK 和语言级别设为 JDK 8，将 `src` 标记为 Sources Root，将 `web` 配置为 Web Resource Directory，并创建 Web Application: Exploded artifact。运行配置选择 Tomcat 8.5 或 9，部署该 exploded artifact。第一次启动时会在 `WEB-INF/data/` 下创建数据库并写入演示账号。

打开应用根路径后登录：

| 账号 | 密码 | 显示名 |
| --- | --- | --- |
| 0001 | 123456 | 李方 |
| 0002 | 123456 | 王伟 |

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
  msgs.jsp       消息及在线用户视图，每 10 秒刷新
  WEB-INF/web.xml
```

## 说明

演示账号密码保存在本地 H2 数据库中，适用于课程练习。正式环境应改用密码哈希、外置数据库和更严格的账号管理。消息目前保存在应用内存中，Tomcat 重启后会清空。
