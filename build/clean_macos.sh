#!/usr/bin/env bash
# JFXChess - A Chess Graphical User Interface
# Copyright (C) 2020-2026 Dominik Klein
#
# This program is free software; you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation; either version 2 of the License, or
# (at your option) any later version.
#
# Cleans macOS package build outputs while preserving manual assets and .gitkeep.

set -euo pipefail

cd "$(dirname "$0")"

readonly BUILD_MACOS_DIR="build_macos"

rm -rf \
    "${BUILD_MACOS_DIR}/staging" \
    "${BUILD_MACOS_DIR}/runtime" \
    "${BUILD_MACOS_DIR}/app-image"
rm -f "${BUILD_MACOS_DIR}/output"/*.dmg
