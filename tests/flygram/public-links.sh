#!/bin/sh
set -eu
cd "$(dirname "$0")/../.."
dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
src=TMessagesProj/src/main/java/org/telegram/messenger
{
    echo 'package org.telegram.messenger; class BuildVars {'
    grep 'public static final String RISEGRAM_LINK_HOST =' "$src/BuildVars.java"
    echo '}'
} > "$dir/BuildVars.java"
java -m jdk.compiler/com.sun.tools.javac.Main -d "$dir" "$dir/BuildVars.java" "$src/FlyPublicLinks.java" tests/flygram/PublicLinksTest.java
java -cp "$dir" org.telegram.messenger.PublicLinksTest
