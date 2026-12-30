"""Trouve automatiquement les bonnes versions Fabric pour Minecraft 1.21.11
et les écrit dans gradle.properties avant la compilation."""
import json
import re
import urllib.request

MC = "1.21.11"


def get(url):
    with urllib.request.urlopen(url, timeout=30) as r:
        return r.read().decode()


def maven_versions(url):
    return re.findall(r"<version>([^<]+)</version>", get(url))


def vkey(v):
    return [int(x) if x.isdigit() else -1 for x in re.split(r"[.+\-]", v)]


props = {}
for line in open("gradle.properties", encoding="utf-8"):
    line = line.strip()
    if line and not line.startswith("#") and "=" in line:
        k, v = line.split("=", 1)
        props[k] = v

# Loader : dernière version stable
loaders = json.loads(get("https://meta.fabricmc.net/v2/versions/loader"))
stable = [l["version"] for l in loaders if l.get("stable")]
if stable:
    props["loader_version"] = stable[0]

# Fabric API : dernière version pour 1.21.11
api = [v for v in maven_versions(
    "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml"
) if v.endswith("+" + MC)]
if api:
    props["fabric_version"] = sorted(api, key=vkey)[-1]

# Loom : on affiche ce qui existe (utile pour le debug)
loom = maven_versions(
    "https://maven.fabricmc.net/fabric-loom/fabric-loom.gradle.plugin/maven-metadata.xml"
)
print("Versions de Loom disponibles :", loom[-25:])

with open("gradle.properties", "w", encoding="utf-8") as f:
    f.write("org.gradle.jvmargs=-Xmx3G\norg.gradle.parallel=true\n")
    for k in ["minecraft_version", "loader_version", "fabric_version", "loom_version", "mod_version"]:
        f.write(f"{k}={props[k]}\n")

print(open("gradle.properties", encoding="utf-8").read())
