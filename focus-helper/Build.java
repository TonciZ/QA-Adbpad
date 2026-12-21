import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

class Build {
    static Path source, sdk, tools, out, jdk;
    static String password;
    static String executable(String name) {
        return name + (System.getProperty("os.name").startsWith("Windows") ? ".exe" : "");
    }
    static void run(Object... command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(Arrays.stream(command).map(Object::toString).toList());
        if (password != null) pb.environment().put("FOCUS_BUILD_PASSWORD", password);
        if (pb.directory(out.toFile()).inheritIO().start().waitFor() != 0)
            throw new IllegalStateException("Companion build failed: " + command[0]);
    }
    public static void main(String[] args) throws Exception {
        source = Path.of("focus-helper").toAbsolutePath();
        sdk = Path.of(args[0]).toAbsolutePath();
        out = Path.of(args[1]).toAbsolutePath();
        tools = sdk.resolve("build-tools/35.0.1");
        jdk = Path.of(System.getProperty("java.home"),"bin");
        Path android = sdk.resolve("platforms/android-35/android.jar");
        Files.createDirectories(out);
        Path work = Files.createTempDirectory(out, "compile-");
        Path classes = Files.createDirectory(work.resolve("classes"));
        Path jar = work.resolve("compiled.jar");
        Path raw = work.resolve("raw.apk");
        Path aligned = work.resolve("aligned.apk");
        Path signed = out.resolve("qa-focus.apk");
        run(jdk.resolve(executable("javac")), "-source","8","-target","8","-bootclasspath",android,
            "-d", classes, source.resolve("FocusService.java"));
        run(jdk.resolve(executable("jar")), "cf", jar, "-C", classes, ".");
        run(jdk.resolve(executable("java")), "-cp", tools.resolve("lib/d8.jar"), "com.android.tools.r8.D8",
            "--lib",android,"--min-api","26","--output",work,jar);
        run(tools.resolve(executable("aapt")), "package","-f","-M",source.resolve("AndroidManifest.xml"),
            "-S",source.resolve("res"),"-I",android,"-F",raw);
        run(jdk.resolve(executable("jar")), "uf", raw, "-C",work,"classes.dex");
        run(tools.resolve(executable("zipalign")), "-f","4",raw,aligned);
        Path dir = Files.createDirectories(Path.of(System.getProperty("user.home"),".android","qa-adbpad"));
        Path keystore = dir.resolve("focus.p12"), secret = dir.resolve("focus.password");
        if (!Files.exists(secret)) Files.writeString(secret, UUID.randomUUID().toString(), StandardOpenOption.CREATE_NEW);
        password = Files.readString(secret).trim();
        if (!Files.exists(keystore)) {
            run(jdk.resolve(executable("keytool")), "-genkeypair","-noprompt","-keystore",keystore,"-storetype","PKCS12",
                "-storepass:env","FOCUS_BUILD_PASSWORD","-alias","focus","-keyalg","RSA","-keysize","3072",
                "-validity","10000","-dname","CN=QA-Adbpad Focus");
        }
        run(jdk.resolve(executable("java")), "-jar",tools.resolve("lib/apksigner.jar"), "sign","--ks",keystore,
            "--ks-pass","env:FOCUS_BUILD_PASSWORD","--out",signed,aligned);
        run(jdk.resolve(executable("java")), "-jar",tools.resolve("lib/apksigner.jar"), "verify",signed);
        try (Stream<Path> paths = Files.walk(work)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }
}
