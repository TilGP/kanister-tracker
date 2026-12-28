# Thin wrapper over Gradle. Uses ./gradlew if present, else system gradle.
GRADLE := $(shell [ -x ./gradlew ] && echo ./gradlew || echo gradle)
PKG := de.tilgp.kanistertracker
# With VERSION=v1.2: versionName=1.2, versionCode=commit count (always increases)
VERSION_ARGS := $(if $(VERSION),-PversionName=$(VERSION:v%=%) -PversionCode=$(shell git rev-list --count HEAD))

.PHONY: build install run clean test wrapper docker-test docker-build release check-release

build:
	$(GRADLE) assembleDebug $(VERSION_ARGS)

install:
	$(GRADLE) installDebug $(VERSION_ARGS)

run: install
	adb shell am start -n $(PKG)/.MainActivity

clean:
	$(GRADLE) clean

test:
	$(GRADLE) testDebugUnitTest

wrapper:
	docker run --rm -v "$(CURDIR)":/src -v kanistertracker-gradle:/root/.gradle kanistertracker-build gradle wrapper --gradle-version 8.10.2

# Run unit tests inside Docker (no local JDK/SDK needed).
docker-test:
	docker build -t kanistertracker-build .
	docker run --rm -v "$(CURDIR)":/src -v kanistertracker-gradle:/root/.gradle kanistertracker-build gradle --no-daemon testDebugUnitTest

# Build the APK inside Docker (no local JDK/SDK needed). Output: app/build/outputs/apk/debug/CanisterTracker.apk
# Signs with ~/.android/debug.keystore from the host (created on first build) so every build has the same key and updates install.
docker-build:
	docker build -t kanistertracker-build .
	@mkdir -p $(HOME)/.android
	docker run --rm -v "$(CURDIR)":/src -v kanistertracker-gradle:/root/.gradle -v $(HOME)/.android:/root/.android kanistertracker-build gradle --no-daemon testDebugUnitTest assembleDebug $(VERSION_ARGS)
	cp app/build/outputs/apk/debug/app-debug.apk app/build/outputs/apk/debug/CanisterTracker.apk

# Usage: make release VERSION=v1.0
# Builds the APK in Docker, tags, pushes, and creates a GitHub release with the APK attached.
# Release notes = commit messages since the previous tag (all commits for the first release).
APK := app/build/outputs/apk/debug/CanisterTracker.apk
PREV := $(shell git describe --tags --abbrev=0 2>/dev/null)
NOTES := app/build/release-notes.md

check-release:
	@[ -n "$(VERSION)" ] || { echo "Usage: make release VERSION=v1.0"; exit 1; }
	@command -v docker >/dev/null || { echo "docker not installed"; exit 1; }
	@docker info >/dev/null 2>&1 || { echo "docker daemon not running"; exit 1; }
	@command -v git >/dev/null || { echo "git not installed"; exit 1; }
	@command -v gh >/dev/null || { echo "gh not installed (brew install gh)"; exit 1; }
	@gh auth status >/dev/null 2>&1 || { echo "gh not authenticated (run: gh auth login)"; exit 1; }
	@git remote get-url origin >/dev/null 2>&1 || { echo "git remote 'origin' not set"; exit 1; }
	@[ -z "$$(git status --porcelain)" ] || { echo "working tree not clean, commit first"; exit 1; }
	@! git rev-parse -q --verify refs/tags/$(VERSION) >/dev/null || { echo "tag $(VERSION) already exists"; exit 1; }

release: check-release docker-build
	git log $(if $(PREV),$(PREV)..)HEAD --format='- %s (%h)' > $(NOTES)
	@echo "Release notes:"; cat $(NOTES)
	git tag -m "$(VERSION)" $(VERSION)
	git push origin HEAD $(VERSION)
	gh release create $(VERSION) "$(APK)" --title "$(VERSION)" --notes-file $(NOTES)
