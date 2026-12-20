.PHONY: check format format-check format-java format-cpp format-frontend \
	format-project format-check-java format-check-cpp format-check-frontend \
	format-check-project lint lint-java \
	lint-cpp lint-frontend test test-java test-cpp build build-java \
	build-cpp build-frontend config-check

MAVEN ?= mvn
JAVA_VERSION ?= 21
JAVA_SERVICES := backend/services/event-service backend/services/api-gateway
CPP_DIR := backend/services/detection-service
CPP_BUILD_DIR := $(CPP_DIR)/build/quality
CPP_WORKER ?= ON
PRETTIER := frontend/node_modules/.bin/prettier

format: format-java format-cpp format-frontend format-project

format-java:
	@for service in $(JAVA_SERVICES); do \
		$(MAVEN) -f "$$service/pom.xml" spotless:apply || exit $$?; \
	done

format-cpp:
	find "$(CPP_DIR)/include" "$(CPP_DIR)/src" "$(CPP_DIR)/tests" -type f \( \
		-name '*.c' -o -name '*.cc' -o -name '*.cpp' -o -name '*.cxx' -o \
		-name '*.h' -o -name '*.hpp' -o -name '*.hxx' \
	\) -print0 | xargs -0 clang-format -i

format-frontend:
	npm --prefix frontend run format

format-project:
	$(PRETTIER) --write \
		".prettierrc.json" "README.md" \
		"backend/.prettierrc" "frontend/package.json" "frontend/*.json" \
		"frontend/index.html" "frontend/eslint.config.js" "frontend/vite.config.ts" \
		"contracts/**/*.json" "docs/**/*.md"

format-check: format-check-java format-check-cpp format-check-frontend format-check-project

format-check-java:
	@for service in $(JAVA_SERVICES); do \
		$(MAVEN) -f "$$service/pom.xml" spotless:check || exit $$?; \
	done

format-check-cpp:
	find "$(CPP_DIR)/include" "$(CPP_DIR)/src" "$(CPP_DIR)/tests" -type f \( \
		-name '*.c' -o -name '*.cc' -o -name '*.cpp' -o -name '*.cxx' -o \
		-name '*.h' -o -name '*.hpp' -o -name '*.hxx' \
	\) -print0 | xargs -0 clang-format --dry-run --Werror

format-check-frontend:
	npm --prefix frontend run format:check

format-check-project:
	$(PRETTIER) --check \
		".prettierrc.json" "README.md" \
		"backend/.prettierrc" "frontend/package.json" "frontend/*.json" \
		"frontend/index.html" "frontend/eslint.config.js" "frontend/vite.config.ts" \
		"contracts/**/*.json" "docs/**/*.md"

lint: lint-java lint-cpp lint-frontend

lint-java:
	@for service in $(JAVA_SERVICES); do \
		$(MAVEN) -Djava.version=$(JAVA_VERSION) -f "$$service/pom.xml" checkstyle:check || exit $$?; \
	done

lint-cpp:
	cmake -S "$(CPP_DIR)" -B "$(CPP_BUILD_DIR)" \
		-DKINETIC_BUILD_KAFKA_WORKER=$(CPP_WORKER) \
		-DCMAKE_CXX_FLAGS="-Wall -Wextra -Wpedantic -Werror"
	cmake --build "$(CPP_BUILD_DIR)"

lint-frontend:
	npm --prefix frontend run lint
	npm --prefix frontend run typecheck

test: test-java test-cpp

test-java:
	@for service in $(JAVA_SERVICES); do \
		$(MAVEN) -Djava.version=$(JAVA_VERSION) -f "$$service/pom.xml" clean test || exit $$?; \
	done

test-cpp: lint-cpp
	ctest --test-dir "$(CPP_BUILD_DIR)" --output-on-failure

build: build-java build-cpp build-frontend

build-java:
	@for service in $(JAVA_SERVICES); do \
		$(MAVEN) -Djava.version=$(JAVA_VERSION) -f "$$service/pom.xml" package -DskipTests || exit $$?; \
	done

build-cpp: lint-cpp

build-frontend:
	npm --prefix frontend run build

config-check:
	@find contracts -type f -name '*.json' -print0 | \
		xargs -0 -n 1 python3 -m json.tool >/dev/null
	docker compose config --quiet

check: format-check lint test build config-check
