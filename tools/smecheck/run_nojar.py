import glob, io, os, subprocess, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", "..")).replace(os.sep, "/")
CACHE = os.path.expanduser("~/.gradle/caches")
JDK = os.path.join(os.environ["JAVA_HOME"], "bin", "") if os.environ.get("JAVA_HOME") else "C:/Program Files/Java/jdk-17/bin/"


def first(pattern):
    found = sorted(glob.glob(os.path.join(CACHE, "**", pattern), recursive=True))
    return found[-1] if found else None


libs = [line.strip() for line in io.open(os.path.join(ROOT, "build/classpath/runClient_minecraftClasspath.txt"), encoding="utf-8") if line.strip()]
extra = [first("kotlin-stdlib-1.9.24.jar"), first("joml-1.10.5.jar"),
         first("forge-1.20.1-47.4.22_mapped_official_1.20.1-recomp.jar"),
         first("runtime-desktop-*.jar"), first("kotlinx-coroutines-core-jvm-*.jar"),
         first("kotlinx-collections-immutable-jvm-*.jar"), first("runtime-saveable-desktop-*.jar")]
classpath0 = [ROOT + "/build/classes/java/main", ROOT + "/build/classes/kotlin/main"] + [e for e in extra if e] + libs
platform_jars=[c for c in classpath0 if c and c.endswith("windows-x86_64.jar") and "bytedeco" in c]
classpath=[c for c in classpath0 if c not in platform_jars]
listing=os.path.join(HERE,"legacy_list.txt")
io.open(listing,"w",encoding="utf-8").write(chr(10).join(platform_jars))
cp = os.pathsep.join(classpath)

name = sys.argv[1] if len(sys.argv) > 1 else "SmeCheck"
out = os.path.join(HERE, "out")
compiled = subprocess.run([JDK + "javac.exe", "-encoding", "UTF-8", "-cp", cp, "-d", out, os.path.join(HERE, name + ".java")],
                          capture_output=True, text=True)
if compiled.returncode != 0:
    print(compiled.stdout + compiled.stderr)
    sys.exit(compiled.returncode)
ran = subprocess.run([JDK + "java.exe", "-Xmx2g", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-DlegacyClassPath.file=" + listing, "-Dsme.root=" + ROOT, "-cp", out + os.pathsep + cp, name] + sys.argv[2:], capture_output=True, text=True, cwd=HERE, encoding="utf-8", errors="replace")
sys.stdout.buffer.write((ran.stdout + ran.stderr).encode("utf-8", "replace"))
sys.exit(ran.returncode)
