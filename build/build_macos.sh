#!/usr/bin/env bash
# JFXChess - A Chess Graphical User Interface
# Copyright (C) 2020-2026 Dominik Klein
#
# This program is free software; you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation; either version 2 of the License, or
# (at your option) any later version.
#
# Builds the macOS .dmg installer into build/build_macos/output/ using the
# local JDK 21 (jlink + jpackage). Uses ad-hoc signing by default; set
# MAC_SIGN_IDENTITY (and optionally MAC_SIGN_KEYCHAIN) for Developer ID signing.

set -euo pipefail

cd "$(dirname "$0")"

readonly APP_NAME="JFXChess"
readonly APP_ID="org.asdfjkl.jfxchess"
readonly APP_CATEGORY="board-games"
readonly APP_MAIN_CLASS="org.asdfjkl.jfxchess.gui.App"
readonly APP_MAIN_JAR="jfxchess-jar-with-dependencies.jar"
readonly APP_ABOUT_URL="https://github.com/asdfjkl/jfxchess"
readonly APP_COPYRIGHT="Copyright (C) 2020-2026 Dominik Klein"
readonly REQUIRED_JAVA_MAJOR="21"

readonly BUILD_MACOS_DIR="build_macos"
readonly BOOK_SRC_DIR="${BUILD_MACOS_DIR}/book"
readonly ENGINE_SRC_DIR="${BUILD_MACOS_DIR}/engine"
readonly RESOURCES_DIR="${BUILD_MACOS_DIR}/resources"
readonly STAGING_DIR="${BUILD_MACOS_DIR}/staging"
readonly RUNTIME_DIR="${BUILD_MACOS_DIR}/runtime"
readonly APP_IMAGE_DIR="${BUILD_MACOS_DIR}/app-image"
readonly OUTPUT_DIR="${BUILD_MACOS_DIR}/output"

readonly ICON_SRC_DIR="../src/main/resources/icons"
readonly ICON_FILE="${RESOURCES_DIR}/jfxchess.icns"
readonly BOOK_FILE="extbook.bin"
readonly ENGINE_MAIN="stockfish"
readonly ENGINE_BOT="stockfish5"
readonly SPLASH_FILE="splash.png"
readonly SPLASH_2X_FILE="splash@2x.png"

readonly JLINK_MODULES="java.base,java.datatransfer,java.desktop,java.logging,java.prefs,java.xml,jdk.charsets"
readonly DEV_ID_PREFIX="Developer ID Application: "
readonly FLATLAF_NATIVES_DIR="com/formdev/flatlaf/natives"
readonly SIGN_MODE_FORCE="force"
readonly SIGN_MODE_IF_UNSIGNED="if-unsigned"

HOST_ARCH=""
FLATLAF_DYLIB_NAME=""
JDK_HOME=""
SIGN_USER_NAME=""
SIGN_FULL_ID=""

# Verify host OS and capture CPU architecture (arm64 or x86_64).
check_host() {
    if [ "$(uname -s)" != "Darwin" ]; then
        echo "Error: build_macos.sh must run on macOS (Darwin)." >&2
        exit 1
    fi

    HOST_ARCH="$(uname -m)"
    FLATLAF_DYLIB_NAME="libflatlaf-macos-${HOST_ARCH}.dylib"
}

# Locate JDK 21 (jlink + jpackage), Maven, and optional signing identity.
resolve_toolchain() {
    if [ -n "${JAVA_HOME:-}" ]; then
        JDK_HOME="${JAVA_HOME}"
    elif [ -x "/usr/libexec/java_home" ]; then
        JDK_HOME="$(/usr/libexec/java_home -v "${REQUIRED_JAVA_MAJOR}" 2>/dev/null || true)"
    fi

    if [ -z "${JDK_HOME}" ] || [ ! -x "${JDK_HOME}/bin/jlink" ] || [ ! -x "${JDK_HOME}/bin/jpackage" ]; then
        echo "Error: JDK ${REQUIRED_JAVA_MAJOR} with jlink and jpackage not found. Set JAVA_HOME." >&2
        exit 1
    fi

    local java_ver
    java_ver="$("${JDK_HOME}/bin/java" -version 2>&1 | head -n 1)"
    if ! echo "${java_ver}" | grep -q "\"${REQUIRED_JAVA_MAJOR}\."; then
        echo "Error: Expected JDK ${REQUIRED_JAVA_MAJOR}, found: ${java_ver}" >&2
        exit 1
    fi

    if ! command -v mvn >/dev/null 2>&1; then
        echo "Error: mvn not found in PATH." >&2
        exit 1
    fi

    if ! command -v zip >/dev/null 2>&1 || ! command -v unzip >/dev/null 2>&1; then
        echo "Error: zip and unzip are required in PATH." >&2
        exit 1
    fi

    if [ -n "${MAC_SIGN_IDENTITY:-}" ]; then
        SIGN_USER_NAME="${MAC_SIGN_IDENTITY#${DEV_ID_PREFIX}}"
        SIGN_FULL_ID="${DEV_ID_PREFIX}${SIGN_USER_NAME}"
    fi
}

# Confirm an engine binary is a Mach-O executable supporting the host architecture.
check_engine_arch() {
    local bin_path="$1"

    if command -v lipo >/dev/null 2>&1; then
        local archs
        archs="$(lipo -archs "${bin_path}" 2>/dev/null || true)"
        if [ -z "${archs}" ]; then
            echo "Error: ${bin_path} is not a valid macOS Mach-O binary." >&2
            exit 1
        fi
        case " ${archs} " in
            *" ${HOST_ARCH} "*|*" ${HOST_ARCH}e "*)
                return 0
                ;;
            *)
                echo "Error: ${bin_path} arch (${archs}) does not match host (${HOST_ARCH})." >&2
                exit 1
                ;;
        esac
    fi

    local file_desc
    file_desc="$(file -b "${bin_path}")"
    if ! echo "${file_desc}" | grep -q "Mach-O" || ! echo "${file_desc}" | grep -q "${HOST_ARCH}"; then
        echo "Error: ${bin_path} is not a ${HOST_ARCH} Mach-O binary (${file_desc})." >&2
        exit 1
    fi
}

# Verify all manually placed assets and static resources exist before building.
check_assets() {
    local missing=0
    local required_file
    for required_file in \
        "${BOOK_SRC_DIR}/${BOOK_FILE}" \
        "${ENGINE_SRC_DIR}/${ENGINE_MAIN}" \
        "${ENGINE_SRC_DIR}/${ENGINE_BOT}" \
        "${ICON_FILE}" \
        "${ICON_SRC_DIR}/${SPLASH_FILE}" \
        "${ICON_SRC_DIR}/${SPLASH_2X_FILE}"
    do
        if [ ! -f "${required_file}" ]; then
            echo "Error: Required file missing: build/${required_file}" >&2
            missing=1
        fi
    done

    if [ "${missing}" -ne 0 ]; then
        echo "Please add the required files listed in build/macos_install_files.txt and retry." >&2
        exit 1
    fi

    check_engine_arch "${ENGINE_SRC_DIR}/${ENGINE_MAIN}"
    check_engine_arch "${ENGINE_SRC_DIR}/${ENGINE_BOT}"
}

# Remove previous generated artifacts while preserving manual assets and .gitkeep.
clean_outputs() {
    rm -rf "${STAGING_DIR}" "${RUNTIME_DIR}" "${APP_IMAGE_DIR}"
    rm -f "${OUTPUT_DIR}"/*.dmg
}

# Build the fat JAR with Maven from repository root.
build_fat_jar() {
    (
        cd ..
        JAVA_HOME="${JDK_HOME}" mvn clean package
    )
}

# Sign a bundled Mach-O binary (Developer ID if configured, else ad-hoc).
sign_macho_bin() {
    local bin_path="$1"
    local sign_mode="$2"

    chmod +x "${bin_path}"
    xattr -dr com.apple.quarantine "${bin_path}" 2>/dev/null || true

    if [ -n "${SIGN_FULL_ID}" ]; then
        local sign_args=(--force --options runtime --timestamp --sign "${SIGN_FULL_ID}")
        if [ -n "${MAC_SIGN_KEYCHAIN:-}" ]; then
            sign_args+=(--keychain "${MAC_SIGN_KEYCHAIN}")
        fi
        codesign "${sign_args[@]}" "${bin_path}"
        return 0
    fi

    if [ "${sign_mode}" = "${SIGN_MODE_FORCE}" ] || ! codesign --verify --strict "${bin_path}" >/dev/null 2>&1; then
        codesign --force --sign - "${bin_path}"
    fi
}

# Extract host FlatLaf dylib out of the staged JAR and strip all embedded natives
# so Apple notarization and Hardened Runtime Library Validation succeed.
stage_flatlaf_native() {
    local staged_jar="${STAGING_DIR}/${APP_MAIN_JAR}"
    local jar_entry="${FLATLAF_NATIVES_DIR}/${FLATLAF_DYLIB_NAME}"
    local out_dylib="${STAGING_DIR}/${FLATLAF_DYLIB_NAME}"

    unzip -p "${staged_jar}" "${jar_entry}" > "${out_dylib}"
    if [ ! -s "${out_dylib}" ]; then
        echo "Error: Failed to extract ${jar_entry} from ${staged_jar}." >&2
        exit 1
    fi

    zip -q -d "${staged_jar}" "${FLATLAF_NATIVES_DIR}/*" "${FLATLAF_NATIVES_DIR}/"
    sign_macho_bin "${out_dylib}" "${SIGN_MODE_FORCE}"
}

# Assemble a clean jpackage input directory free of .gitkeep and .DS_Store files.
stage_payload() {
    mkdir -p "${STAGING_DIR}/book" "${STAGING_DIR}/engine"

    cp "../target/${APP_MAIN_JAR}" "${STAGING_DIR}/"
    cp "${ICON_SRC_DIR}/${SPLASH_FILE}" "${STAGING_DIR}/${SPLASH_FILE}"
    cp "${ICON_SRC_DIR}/${SPLASH_2X_FILE}" "${STAGING_DIR}/${SPLASH_2X_FILE}"
    cp "${BOOK_SRC_DIR}/${BOOK_FILE}" "${STAGING_DIR}/book/${BOOK_FILE}"
    cp "${ENGINE_SRC_DIR}/${ENGINE_MAIN}" "${STAGING_DIR}/engine/${ENGINE_MAIN}"
    cp "${ENGINE_SRC_DIR}/${ENGINE_BOT}" "${STAGING_DIR}/engine/${ENGINE_BOT}"

    stage_flatlaf_native
    sign_macho_bin "${STAGING_DIR}/engine/${ENGINE_MAIN}" "${SIGN_MODE_IF_UNSIGNED}"
    sign_macho_bin "${STAGING_DIR}/engine/${ENGINE_BOT}" "${SIGN_MODE_IF_UNSIGNED}"
}

# Build a trimmed JDK 21 runtime image using jlink.
build_runtime() {
    "${JDK_HOME}/bin/jlink" \
        --add-modules "${JLINK_MODULES}" \
        --strip-debug \
        --no-man-pages \
        --no-header-files \
        --compress=zip-6 \
        --output "${RUNTIME_DIR}"
}

# Build JFXChess.app with jpackage (single --app-version flag synced by SyncVersion.java).
build_app_image() {
    local sign_opts=()
    if [ -n "${SIGN_USER_NAME}" ]; then
        sign_opts+=(--mac-sign --mac-signing-key-user-name "${SIGN_USER_NAME}")
        if [ -n "${MAC_SIGN_KEYCHAIN:-}" ]; then
            sign_opts+=(--mac-signing-keychain "${MAC_SIGN_KEYCHAIN}")
        fi
    fi

    mkdir -p "${APP_IMAGE_DIR}"

    "${JDK_HOME}/bin/jpackage" \
        --type app-image \
        -n "${APP_NAME}" \
        -i "${STAGING_DIR}" \
        --main-jar "${APP_MAIN_JAR}" \
        --main-class "${APP_MAIN_CLASS}" \
        --runtime-image "${RUNTIME_DIR}" \
        --icon "${ICON_FILE}" \
        --app-version 27.1.0 \
        --mac-package-identifier "${APP_ID}" \
        --mac-package-name "${APP_NAME}" \
        --mac-app-category "${APP_CATEGORY}" \
        --java-options '-splash:$APPDIR/splash.png' \
        --java-options '-Dapple.laf.useScreenMenuBar=true' \
        --java-options '-Dapple.awt.application.name=JFXChess' \
        --java-options '-Dapple.awt.application.appearance=system' \
        --java-options '-Dflatlaf.nativeLibraryPath=$APPDIR' \
        --copyright "${APP_COPYRIGHT}" \
        ${sign_opts[@]+"${sign_opts[@]}"} \
        -d "${APP_IMAGE_DIR}"
}

# Wrap the audited .app bundle into a drag-to-Applications .dmg with host arch suffix.
build_dmg_pkg() {
    mkdir -p "${OUTPUT_DIR}"

    local plist="${APP_IMAGE_DIR}/${APP_NAME}.app/Contents/Info.plist"
    local app_version
    app_version="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "${plist}")"

    "${JDK_HOME}/bin/jpackage" \
        --type dmg \
        --app-image "${APP_IMAGE_DIR}/${APP_NAME}.app" \
        -n "${APP_NAME}" \
        --app-version "${app_version}" \
        --icon "${ICON_FILE}" \
        --about-url "${APP_ABOUT_URL}" \
        -d "${OUTPUT_DIR}"

    local dmg_file="${OUTPUT_DIR}/${APP_NAME}-${app_version}.dmg"
    if [ ! -f "${dmg_file}" ]; then
        echo "Error: Expected .dmg artifact not found: ${dmg_file}" >&2
        exit 1
    fi

    local arch_dmg="${OUTPUT_DIR}/${APP_NAME}-${app_version}-${HOST_ARCH}.dmg"
    mv "${dmg_file}" "${arch_dmg}"

    if [ -n "${SIGN_FULL_ID}" ]; then
        local sign_args=(--force --timestamp --sign "${SIGN_FULL_ID}")
        if [ -n "${MAC_SIGN_KEYCHAIN:-}" ]; then
            sign_args+=(--keychain "${MAC_SIGN_KEYCHAIN}")
        fi
        codesign "${sign_args[@]}" "${arch_dmg}"
    fi

    echo "=== Package ready: build/${arch_dmg} ==="
}

# Verify bundle layout, executable engines, signed FlatLaf dylib, and clean JAR.
audit_bundle() {
    local app_bundle="${APP_IMAGE_DIR}/${APP_NAME}.app"
    local app_contents="${app_bundle}/Contents/app"
    local expected_file
    for expected_file in \
        "${app_contents}/${APP_MAIN_JAR}" \
        "${app_contents}/${FLATLAF_DYLIB_NAME}" \
        "${app_contents}/${SPLASH_FILE}" \
        "${app_contents}/${SPLASH_2X_FILE}" \
        "${app_contents}/book/${BOOK_FILE}" \
        "${app_contents}/engine/${ENGINE_MAIN}" \
        "${app_contents}/engine/${ENGINE_BOT}"
    do
        if [ ! -f "${expected_file}" ]; then
            echo "Error: Missing expected bundled file: ${expected_file}" >&2
            exit 1
        fi
    done

    if [ ! -x "${app_contents}/engine/${ENGINE_MAIN}" ] || [ ! -x "${app_contents}/engine/${ENGINE_BOT}" ]; then
        echo "Error: Bundled engine binary is not executable." >&2
        exit 1
    fi

    local jar_natives
    jar_natives="$(unzip -Z1 "${app_contents}/${APP_MAIN_JAR}" | grep -iE '\.(dylib|jnilib|dll|so)$' || true)"
    if [ -n "${jar_natives}" ]; then
        echo "Error: Embedded native libraries remain inside bundled JAR:" >&2
        echo "${jar_natives}" >&2
        exit 1
    fi

    codesign --verify --strict "${app_contents}/${FLATLAF_DYLIB_NAME}"
    codesign --verify --deep --strict "${app_bundle}"

    local stray_files
    stray_files="$(find "${app_contents}" \( -name '.gitkeep' -o -name '.DS_Store' \))"
    if [ -n "${stray_files}" ]; then
        echo "Error: Stray metadata files bundled in ${app_contents}:" >&2
        echo "${stray_files}" >&2
        exit 1
    fi
}

main() {
    check_host
    resolve_toolchain
    check_assets
    clean_outputs
    build_fat_jar
    stage_payload
    build_runtime
    build_app_image
    audit_bundle
    build_dmg_pkg
}

main "$@"
