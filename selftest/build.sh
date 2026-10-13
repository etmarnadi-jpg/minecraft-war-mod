#!/bin/zsh
# Builds selftest/bctest.jar (needs ../bedrockcontrols-2.0.0.jar built first).
set -e
cd "${0:A:h}"
MC=~/Library/Application\ Support/minecraft
CP="$MC/versions/26.3/26.3.jar:../bedrockcontrols-2.0.0.jar:$(ls ../deps/modules/*.jar | tr '\n' ':')$(find "$MC/libraries" -name '*.jar' | tr '\n' ':')"
rm -rf out && mkdir out
javac --release 25 -cp "$CP" -d out $(find src -name '*.java')
cp -R res/. out/
jar cf bctest.jar -C out .
echo "built bctest.jar"
