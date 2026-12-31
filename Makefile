# AndroidTweaker — dev shortcuts. Run `make help`.
# Requires JDK 17+ and Android SDK Platform 37.2. See CONTRIBUTING.md.

GRADLEW := ./gradlew
APK := app/release/androidtweaker.apk

# Fall back to the usual install locations when these are unset.
ifndef JAVA_HOME
JAVA_HOME := $(shell /usr/libexec/java_home -v 17+ 2>/dev/null)
endif
ifndef ANDROID_HOME
ANDROID_HOME := $(firstword $(wildcard $(HOME)/Library/Android/sdk $(HOME)/Android/Sdk))
endif
ifneq ($(JAVA_HOME),)
export JAVA_HOME
endif
ifneq ($(ANDROID_HOME),)
export ANDROID_HOME
endif

# rustup's toolchain has the Android targets; another install usually lacks them.
CARGO := $(if $(shell command -v rustup),rustup run stable cargo,cargo)

.DEFAULT_GOAL := help

help: ## Show this list
	@grep -E '^[a-z-]+[^:]*:.* ## ' $(MAKEFILE_LIST) | sort | awk -F'## ' '{split($$1, a, ":"); printf "  %-12s %s\n", a[1], $$2}'

doctor: ## Check toolchain (JDK 17+, Gradle 9.9, Android SDK 37.2)
	@test -n "$$JAVA_HOME" || (echo "JAVA_HOME unset — point it at JDK 17 or newer"; exit 1)
	@"$$JAVA_HOME/bin/java" -version 2>&1 | head -n 1
	@$(GRADLEW) --version 2>/dev/null | grep -E "^(Gradle|JVM:)" || echo "wrapper dist download needed (network)"
	@test -n "$$ANDROID_HOME" || (echo "ANDROID_HOME unset"; exit 1)
	@test -d "$$ANDROID_HOME" || (echo "ANDROID_HOME missing: $$ANDROID_HOME"; exit 1)
	@test -d "$$ANDROID_HOME/platforms/android-37.2" || (echo "Install Android SDK Platform 37.2 (sdkmanager \"platforms;android-37.2\")"; exit 1)
	@echo "toolchain OK"

test: ## Quick JVM unit tests: domain logic and app code, no screen rendering
	$(GRADLEW) :domain:test :app:testDebugUnitTest -PquickTests

test-ui: ## All JVM tests, including screen rendering and navigation checks (as CI runs them)
	$(GRADLEW) :domain:test :app:testDebugUnitTest

docs-screenshots: ## Render the README and docs images into app/build/outputs/roborazzi/docs
	$(GRADLEW) :app:testDebugUnitTest --tests '*.DocsScreenshotTest' -PdocsScreenshots

debug: ## Build debug APK
	$(GRADLEW) :app:assembleDebug

preview: ## Build an APK to try a change beside the released app
	$(GRADLEW) :app:assemblePreview
	@sh scripts/check-signature.sh app/build/outputs/apk/preview/app-preview.apk

release: ## Build and stage a release, for all phones and for each processor type, with your configured signing key
	$(GRADLEW) :app:stageReleaseApk -PsplitApks
	@python3 scripts/check-split-apks.py
	@ls -lh app/release/*.apk

baseline-profile: ## Record what Android compiles for a fast start (needs a rooted emulator)
	@sh scripts/baseline-profile.sh

check-release: ## Fail if the committed release APK does not match the source version
	@sh scripts/check-release-apk.sh $(APK)

publish: ## Publish the committed release APK on GitHub; asks before it does
	@sh scripts/publish-release.sh

verify: ## Verify release signature (needs release built)
	@"$$(ls -d "$$ANDROID_HOME"/build-tools/* | sort -V | tail -n 1)/apksigner" verify --print-certs $(APK) | head -n 2

install: release ## Install release on connected device (adb)
	adb install -r $(APK) || sh scripts/install-doctor.sh $(APK)

install-doctor: ## Explain why the built APK will not install over the phone's copy
	@sh scripts/install-doctor.sh $(APK)

lint-engine: ## Check the Rust formatting and code, and the repository scripts
	@for crate in engine measure; do (cd $$crate && $(CARGO) fmt --check && $(CARGO) clippy --all-targets --locked -- -D warnings) || exit 1; done
	@for f in scripts/*.sh engine/scripts/tweaks/*.sh; do sh -n "$$f" || exit 1; done; bash -n engine/build.sh

test-engine: lint-engine ## Test the engine and the measure library on simulated device files
	cd engine && $(CARGO) test --locked --quiet
	cd measure && $(CARGO) test --locked --quiet

check: test test-engine ## Quick JVM tests and engine tests

check-all: test-ui test-engine ## Everything CI runs: all JVM tests (with screen rendering) and engine checks

clean: ## Remove build outputs
	$(GRADLEW) clean

.PHONY: help doctor test test-ui docs-screenshots check-all debug preview release baseline-profile check-release publish install-doctor verify install lint-engine test-engine check clean
