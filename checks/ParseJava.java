import javax.tools.*;
import com.sun.source.util.JavacTask;
import java.nio.file.*;
import java.util.*;

class ParseJava {
    public static void main(String[] args) throws Exception {
        var paths = new ArrayList<Path>();
        try (var walk = Files.walk(Path.of("app/src/main/java"))) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(paths::add);
        }
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("JDK required");
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var fm = compiler.getStandardFileManager(diagnostics, null, null)) {
            var task = (JavacTask) compiler.getTask(null, fm, diagnostics,
                    List.of("-source", "17", "-proc:none"), null,
                    fm.getJavaFileObjectsFromPaths(paths));
            for (var unit : task.parse()) { }
        }
        for (var d : diagnostics.getDiagnostics()) {
            System.err.println(d);
            if (d.getKind() == Diagnostic.Kind.ERROR) System.exit(1);
        }
        System.out.println("PASS: Java syntax parsed for " + paths.size() + " files (not Android type/link check).");
    }
}
