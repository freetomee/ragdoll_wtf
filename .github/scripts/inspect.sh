#!/usr/bin/env bash
# Aide au debug : signatures (javap) de quelques classes de Minecraft.
set +e
gradle -q dumpClasspath || exit 0
CP=$(paste -sd: classpath.txt)
mkdir -p ci-out
rm -f ci-out/javap.txt ci-out/javap_code.txt
if [ -f .github/scripts/javap.txt ]; then
  while read -r cls; do
    [ -z "$cls" ] && continue
    echo "===== $cls" >> ci-out/javap.txt
    javap -p -cp "$CP" "$cls" >> ci-out/javap.txt 2>&1
  done < .github/scripts/javap.txt
fi
if [ -f .github/scripts/javap_code.txt ]; then
  while read -r cls; do
    [ -z "$cls" ] && continue
    echo "===== $cls" >> ci-out/javap_code.txt
    javap -p -c -cp "$CP" "$cls" 2>&1 | grep -E "^  [a-z].*\(|invoke" | sed -E 's/^ +[0-9]+: //; s/#[0-9]+(, +[0-9]+)? +//' >> ci-out/javap_code.txt
  done < .github/scripts/javap_code.txt
fi
