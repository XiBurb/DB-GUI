"""Вызовите на целевой ОС после tools/build.py. Создаёт app-image с собственной Java."""
from pathlib import Path
import argparse,os,subprocess
p=argparse.ArgumentParser()
p.add_argument('--jdk',default=os.environ.get('JAVA_HOME'),type=Path)
p.add_argument('--input',required=True,type=Path)
p.add_argument('--dest',required=True,type=Path)
a=p.parse_args()
if not a.jdk:p.error('Укажите JDK 21 с JavaFX.')
subprocess.run([str(a.jdk/'bin'/('jpackage.exe' if os.name=='nt' else 'jpackage')),'--type','app-image','--name','SchoolJournal',
    '--app-version','2.0','--vendor','АВТ-414','--description','Классный журнал',
    '--icon',str(Path(__file__).resolve().parents[1]/'assets'/('journal.ico' if os.name=='nt' else 'journal.icns')),'--input',str(a.input.resolve()),'--dest',str(a.dest.resolve()),'--main-jar','journal.jar','--main-class','journal.Main',
    '--add-modules','javafx.controls,javafx.swing,java.sql,java.naming,java.security.jgss,jdk.crypto.ec,jdk.localedata',
    '--java-options','-Dfile.encoding=UTF-8','--java-options','-Duser.language=ru',
    '--java-options','--add-modules=javafx.controls,javafx.swing',
    '--jlink-options','--strip-debug --no-man-pages --no-header-files --strip-native-commands'],check=True)
