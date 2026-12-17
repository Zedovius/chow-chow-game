import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import java.io.File;
import java.io.FileInputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.zip.ZipFile;

/** Firma la app y comprueba que esté completa y que Android la aceptaría. Lo corre tools/app.mjs: Firmar sin-firmar.apk firmada.apk llave clave */
class Firmar {
    public static void main(String[] args) throws Exception {
        File in = new File(args[0]);
        File out = new File(args[1]);
        char[] password = args[3].toCharArray();
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (FileInputStream file = new FileInputStream(args[2])) {
            store.load(file, password);
        }
        String alias = store.aliases().nextElement();
        PrivateKey key = (PrivateKey) store.getKey(alias, password);
        X509Certificate certificate = (X509Certificate) store.getCertificate(alias);
        ApkSigner.SignerConfig signer = new ApkSigner.SignerConfig.Builder(alias, key, List.of(certificate)).build();
        new ApkSigner.Builder(List.of(signer)).setInputApk(in).setOutputApk(out).build().sign();

        ApkVerifier.Result result = new ApkVerifier.Builder(out).build().verify();
        if (!result.isVerified()) {
            System.err.println("La firma no es válida: " + result.getAllErrors());
            System.exit(1);
        }
        try (ZipFile app = new ZipFile(out)) {
            for (String name : new String[] {"classes.dex", "resources.arsc", "assets/juego/index.html", "assets/juego/js/main.js"}) {
                if (app.getEntry(name) != null) continue;
                System.err.println("A la app le falta " + name);
                System.exit(1);
            }
        }
    }
}
