package journal;

import java.io.*;
import java.util.*;
import java.util.function.Supplier;
import java.util.jar.*;

/** Код форм находится в прикладных DLL. На Mac тот же байт-код загружает библиотека dylib. */
public final class NativeModules {
    private static native byte[] OpenJournal();
    private static native byte[] OpenReferences();
    private static native byte[] OpenDocuments();
    private static native byte[] OpenAnalytics();
    private static native byte[] OpenSettings();
    private static native byte[] OpenHelp();
    private record Entry(String export,Supplier<byte[]> read) {}
    private final Map<String,Entry> allowed=Map.of(
            "Grades",new Entry("OpenJournal",NativeModules::OpenJournal),
            "References",new Entry("OpenReferences",NativeModules::OpenReferences),
            "Reports",new Entry("OpenDocuments",NativeModules::OpenDocuments),
            "Analytics",new Entry("OpenAnalytics",NativeModules::OpenAnalytics),
            "Settings",new Entry("OpenSettings",NativeModules::OpenSettings),
            "Help",new Entry("OpenHelp",NativeModules::OpenHelp));
    private final Map<String,Feature> loaded=new HashMap<>();
    public Feature get(Model.Menu item){
        Entry e=allowed.get(item.module());
        if(e==null || !e.export().equals(item.entry()))throw new IllegalArgumentException("Неизвестная функция меню.");
        return loaded.computeIfAbsent(item.module(),name->{
            try{
                var library=Model.BIN.resolve("modules").resolve(System.mapLibraryName(name));
                System.load(library.toAbsolutePath().toString());
                var classes=new HashMap<String,byte[]>();
                try(var jar=new JarInputStream(new ByteArrayInputStream(e.read().get()))){
                    for(var ent=jar.getNextJarEntry(); ent!=null; ent=jar.getNextJarEntry()){
                        String f=ent.getName();
                        if(f.endsWith(".class"))classes.put(f.substring(0,f.length()-6).replace('/','.'),jar.readAllBytes());
                    }
                }
                var loader=new ClassLoader(Feature.class.getClassLoader()){
                    @Override protected Class<?> findClass(String n) throws ClassNotFoundException {
                        byte[] b=classes.get(n);
                        if(b==null)throw new ClassNotFoundException(n);
                        return defineClass(n,b,0,b.length);
                    }
                };
                return loader.loadClass("journal.features."+name).asSubclass(Feature.class).getConstructor().newInstance();
            }catch(ReflectiveOperationException|IOException|LinkageError ex){
                throw new IllegalStateException(I18n.format("Не удалось загрузить модуль %s (%s). Проверьте папку modules.",name,e.export()),ex);
            }
        });
    }
}
