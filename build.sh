#!/bin/zsh
# Builds bedrockcontrols-2.0.0.jar (shield controls + war machines). `./build.sh --install` also copies it to the game's mods folder.
set -e
cd "${0:A:h}"
MC=~/Library/Application\ Support/minecraft
CP="$MC/versions/26.3/26.3.jar:$(ls deps/modules/*.jar | tr '\n' ':')$(find "$MC/libraries" -name '*.jar' | tr '\n' ':')"
python3 tools/gen_assets.py
rm -rf out && mkdir -p out
javac --release 25 -cp "$CP" -d out $(find src -name '*.java')
cp -R res/. out/
jar cf bedrockcontrols-2.0.0.jar -C out .
echo "built bedrockcontrols-2.0.0.jar"
if [ "$1" = "--install" ]; then
  rm -f "$MC/mods/bedrockcontrols-1.0.0.jar" "$MC/mods/bedrockcontrols-2.0.0.jar"
  cp bedrockcontrols-2.0.0.jar "$MC/mods/"
  [ -f "$MC/mods/fabric-api.jar" ] || cp deps/fabric-api.jar "$MC/mods/fabric-api-0.162.0+26.3.jar"
  echo "installed"
fi
