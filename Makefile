.PHONY: build package install clean

MAVEN ?= mvn
MODS_DIR ?= ../../mods

build: package
	@set -e; jar_name="$$($(MAVEN) --quiet --non-recursive help:evaluate -Dexpression=project.build.finalName -DforceStdout)"; \
		test -f "target/$$jar_name.jar"; \
		mkdir -p "$(MODS_DIR)"; \
		cp "target/$$jar_name.jar" "$(MODS_DIR)/"

package:
	$(MAVEN) --batch-mode verify

install: build

clean:
	$(MAVEN) --batch-mode clean
