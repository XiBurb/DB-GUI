"""Собирает Java-клиент и загружаемые модули. Нужны JDK 21 с JavaFX и компилятор C."""
import argparse
import io
import os
from pathlib import Path
import shutil
import subprocess
import sys
from zipfile import ZipFile, ZIP_DEFLATED

ROOT = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("--jdk", type=Path, default=os.environ.get("JAVA_HOME"))
parser.add_argument("--target", choices=["mac", "win"], default="win" if os.name=="nt" else "mac")
parser.add_argument("--cc", default=os.environ.get("CC", "cl" if os.name=="nt" else "cc"))
parser.add_argument("--jni-include", type=Path, help="Заголовки целевой системы при кросс-компиляции DLL")
parser.add_argument("--out", type=Path)
args = parser.parse_args()
if not args.jdk: parser.error("Укажите --jdk или JAVA_HOME (JDK 21 с модулями JavaFX).")
jdk=Path(args.jdk).resolve()
out=(args.out or ROOT/"build"/args.target).resolve()
classes=out/"classes"; features=out/"features"; payload=out/"payload"
for folder in [classes,features,payload/"modules"]: folder.mkdir(parents=True,exist_ok=True)
def java(tool):
    return str(jdk/"bin"/(tool+(".exe" if os.name=="nt" else "")))
libs=sorted((ROOT/"lib").glob("*.jar"))
cp=os.pathsep.join(map(str,libs))
javac=[java("javac"),"--release","21","-encoding","UTF-8","--add-modules","javafx.controls,javafx.swing"]
def build_classes(src,dst,classpath):
    subprocess.run([*javac,"-cp",classpath,"-d",str(dst),*map(str,sorted(src.rglob("*.java")))],check=True)
build_classes(ROOT/"src/main/java",classes,cp)
shutil.copytree(ROOT/"src/main/resources",classes,dirs_exist_ok=True)
build_classes(ROOT/"src/features/java",features,cp+os.pathsep+str(classes))
for lib in libs:shutil.copy2(lib,payload/lib.name)
manifest="Manifest-Version: 1.0\nMain-Class: journal.Main\nClass-Path: "+" ".join(p.name for p in libs)+"\n\n"
(out/"MANIFEST.MF").write_text(manifest,encoding="ascii")
subprocess.run([java("jar"),"--create","--file",str(payload/"journal.jar"),"--manifest",str(out/"MANIFEST.MF"),"-C",str(classes),"."],check=True)
for sub in ["config","assets"]:shutil.copytree(ROOT/sub,payload/sub,dirs_exist_ok=True)
entries={"Grades":"OpenJournal","References":"OpenReferences","Reports":"OpenDocuments","Analytics":"OpenAnalytics","Settings":"OpenSettings","Help":"OpenHelp"}
inc=(args.jni_include or jdk/"include").resolve()
for name,entry in entries.items():
    buf=io.BytesIO()
    with ZipFile(buf,"w",ZIP_DEFLATED) as jar:
        for p in sorted((features/"journal/features").glob(name+"*.class")):
            jar.write(p,p.relative_to(features).as_posix())
    raw=buf.getvalue()
    array=",\n".join(",".join(str(b) for b in raw[i:i+28]) for i in range(0,len(raw),28))
    hdr=out/"generated"/name;hdr.mkdir(parents=True,exist_ok=True)
    (hdr/"module_data.h").write_text("#define FEATURE_ENTRY "+entry+"\n#define JNI_ENTRY Java_journal_NativeModules_"+entry+
                                    "\nstatic const unsigned char feature_jar[] = {\n"+array+"\n};\n")
    native=payload/"modules"/(name+".dll" if args.target=="win" else "lib"+name+".dylib")
    includes=[inc,inc/("win32" if args.target=="win" else "darwin"),hdr]
    source=str(ROOT/"native/module.c")
    if Path(args.cc).stem.lower()=="cl":
        command=[args.cc,"/nologo","/LD","/O2",*["/I"+str(p) for p in includes],source,"/link","/OUT:"+str(native)]
    else:
        command=[args.cc,"-O2","-shared" if args.target=="win" else "-dynamiclib",*["-I"+str(p) for p in includes],source,"-o",str(native)]
    subprocess.run(command,cwd=hdr,check=True)
print(payload)
