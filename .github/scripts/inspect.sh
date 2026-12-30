#!/usr/bin/env bash
# Aide au debug : liste des classes de Minecraft, signatures (javap) et textures vanilla de référence.
set +e
gradle -q dumpClasspath || exit 0
CP=$(paste -sd: classpath.txt)
mkdir -p ci-out
for jar in $(cat classpath.txt); do
  if unzip -Z1 "$jar" 2>/dev/null | grep -q '^net/minecraft/world/entity/Entity.class$'; then
    unzip -Z1 "$jar" | grep '\.class$' | grep -v '\$' | sed 's/\.class$//; s#/#.#g' | sort > ci-out/classes.txt
  fi
done
wc -l ci-out/classes.txt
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
    javap -p -c -cp "$CP" "$cls" >> ci-out/javap_code.txt 2>&1
  done < .github/scripts/javap_code.txt
fi
