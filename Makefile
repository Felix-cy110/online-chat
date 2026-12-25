JDK8_HOME ?= /tmp/online-chat-run/jdk8/Contents/Home
TOMCAT_HOME ?= /tmp/online-chat-run/tomcat
APP_DIR := $(TOMCAT_HOME)/webapps/online-chat

.PHONY: dev-gui
dev-gui:
	@test -x "$(JDK8_HOME)/bin/javac" || { echo "未找到 JDK 8，请设置 JDK8_HOME"; exit 1; }
	@test -x "$(TOMCAT_HOME)/bin/catalina.sh" || { echo "未找到 Tomcat，请设置 TOMCAT_HOME"; exit 1; }
	@if lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null; then echo "8080 端口已占用，请先停止已有服务。"; exit 1; fi
	@mkdir -p "$(APP_DIR)/WEB-INF/classes"
	@echo "正在编译聊天室…"
	@"$(JDK8_HOME)/bin/javac" -encoding UTF-8 -cp "web/WEB-INF/lib/*:$(TOMCAT_HOME)/lib/servlet-api.jar" -d "$(APP_DIR)/WEB-INF/classes" src/cn/onlinechat/*/*.java
	@cp -R web/. "$(APP_DIR)/"
	@echo "启动完成后访问 http://localhost:8080/online-chat/ （Ctrl+C 停止）"
	@JAVA_HOME="$(JDK8_HOME)" JRE_HOME="$(JDK8_HOME)" CATALINA_HOME="$(TOMCAT_HOME)" CATALINA_BASE="$(TOMCAT_HOME)" "$(TOMCAT_HOME)/bin/catalina.sh" run
