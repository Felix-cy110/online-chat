JDK8_HOME ?= $(if $(wildcard /tmp/online-chat-run/jdk8/Contents/Home/bin/java),/tmp/online-chat-run/jdk8/Contents/Home,$(HOME)/.local/online-chat/zulu8.jdk/Contents/Home)
TOMCAT_HOME ?= $(if $(wildcard /tmp/online-chat-run/tomcat/lib/servlet-api.jar),/tmp/online-chat-run/tomcat,$(HOME)/.local/online-chat/tomcat)
APP_DIR := $(TOMCAT_HOME)/webapps/online-chat
JAVA_SOURCES := $(shell find src -type f -name '*.java')
CLASSPATH := web/WEB-INF/lib/*:$(TOMCAT_HOME)/lib/servlet-api.jar

.PHONY: dev-gui test check-tools
dev-gui: check-tools
	@test -x "$(TOMCAT_HOME)/bin/catalina.sh" || { echo "未找到 Tomcat 启动脚本，请设置 TOMCAT_HOME"; exit 1; }
	@if lsof -nP -iTCP:8080 -sTCP:LISTEN >/dev/null; then echo "8080 端口已占用，请先停止已有服务。"; exit 1; fi
	@mkdir -p "$(APP_DIR)/WEB-INF/classes"
	@echo "正在编译聊天室…"
	@"$(JDK8_HOME)/bin/javac" -encoding UTF-8 -cp "$(CLASSPATH)" -d "$(APP_DIR)/WEB-INF/classes" $(JAVA_SOURCES)
	@cp -R web/. "$(APP_DIR)/"
	@echo "启动完成后访问 http://localhost:8080/online-chat/ （Ctrl+C 停止）"
	@JAVA_HOME="$(JDK8_HOME)" JRE_HOME="$(JDK8_HOME)" CATALINA_HOME="$(TOMCAT_HOME)" CATALINA_BASE="$(TOMCAT_HOME)" "$(TOMCAT_HOME)/bin/catalina.sh" run

check-tools:
	@test -x "$(JDK8_HOME)/bin/javac" && test -x "$(JDK8_HOME)/bin/java" || { echo "未找到 JDK 8，请设置 JDK8_HOME"; exit 1; }
	@test -f "$(TOMCAT_HOME)/lib/servlet-api.jar" || { echo "未找到 Tomcat，请设置 TOMCAT_HOME"; exit 1; }

test: check-tools
	@set -e; \
	work=$$(mktemp -d "$${TMPDIR:-/tmp}/online-chat-test.XXXXXXXX"); \
	trap 'rm -rf "$$work"' EXIT; \
	"$(JDK8_HOME)/bin/javac" -encoding UTF-8 -cp "$(CLASSPATH)" -d "$$work" $(JAVA_SOURCES) $$(find test -name '*.java'); \
	"$(JDK8_HOME)/bin/java" -cp "$$work:$(CLASSPATH)" cn.onlinechat.ServiceRegressionTest "$$work/data" exercise; \
	"$(JDK8_HOME)/bin/java" -cp "$$work:$(CLASSPATH)" cn.onlinechat.ServiceRegressionTest "$$work/data" restart
