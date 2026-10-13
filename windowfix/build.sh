#!/bin/zsh
# Builds windowfix.jar and installs it into the Minecraft mods folder.
set -e
cd "${0:A:h}"
MC=~/Library/Application\ Support/minecraft
L="$MC/libraries"
CP="$MC/versions/26.3/26.3.jar:$L/net/fabricmc/sponge-mixin/0.17.4+mixin.0.8.7/sponge-mixin-0.17.4+mixin.0.8.7.jar:$L/org/lwjgl/lwjgl-sdl/3.4.3/lwjgl-sdl-3.4.3.jar:$L/org/lwjgl/lwjgl/3.4.3/lwjgl-3.4.3.jar"
rm -rf out && mkdir -p out
javac --release 25 -cp "$CP" -d out src/ethan/windowfix/mixin/WindowMixin.java
cp res/* out/
jar cf windowfix-1.0.0.jar -C out .
cp windowfix-1.0.0.jar "$MC/mods/"
echo "installed $MC/mods/windowfix-1.0.0.jar"
