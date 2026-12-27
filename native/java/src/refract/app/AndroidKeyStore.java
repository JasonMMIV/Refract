package refract.app;

import android.security.keystore.KeyGenParameterSpec;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SyncFailedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidParameterException;
import java.security.Key;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.KeyStoreSpi;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import javax.crypto.KeyGeneratorSpi;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import refract.Runtime;

/**
 * Software AndroidKeyStore for the PC runtime.
 *
 * <p>Apps reach AndroidKeyStore-backed AES keys through androidx.security's MasterKeys,
 * EncryptedSharedPreferences and Tink's AndroidKeystore integration (the EOS SDK keychain is one
 * of them). There is no TEE here: keys are random AES keys kept in the app's data directory and
 * handed to the JVM's SunJCE as RAW keys, so Cipher.getInstance("AES/GCM/NoPadding") works with
 * them unchanged.
 */
public final class AndroidKeyStore {
    public static final String NAME = "AndroidKeyStore";

    private static final String STORE_FILE = "refract-keystore.properties";
    private static final Map<String, byte[]> keys = new HashMap<>();
    private static boolean loaded;
    // The store file exists but could not be read (I/O error or corrupt contents). Leave it
    // untouched instead of overwriting it with only the keys generated in this session.
    private static boolean loadFailed;

    private AndroidKeyStore() {}

    /** Registers the JCA provider (idempotent). Called once at process start. */
    public static synchronized void install() {
        if (Security.getProvider(NAME) == null)
            Security.addProvider(new ProviderImpl());
    }

    private static File storeFile() {
        if (Runtime.DATA_DIR.isEmpty()) return null;
        String guestDir = Runtime.DATA_DIR + "/files";
        String hostDir = Runtime.hostPath(guestDir);
        if (hostDir == null || hostDir.isEmpty() || hostDir.equals(guestDir)) return null;
        File dir = new File(hostDir);
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        return new File(dir, STORE_FILE);
    }

    private static void loadLocked() {
        if (loaded) return;
        loaded = true;
        File file = storeFile();
        if (file == null || !file.isFile()) return;
        Properties props = new Properties();
        try (InputStream in = new FileInputStream(file)) {
            props.load(in);
        } catch (IOException | IllegalArgumentException e) {
            loadFailed = true;
            Runtime.log(5, NAME, "cannot read " + file + ": " + e);
            return;
        }
        for (String alias : props.stringPropertyNames()) {
            try {
                keys.put(alias, Base64.getDecoder().decode(props.getProperty(alias)));
            } catch (IllegalArgumentException e) {
                Runtime.log(5, NAME, "ignoring malformed key " + alias + " in " + file);
            }
        }
    }

    private static void saveLocked() {
        if (loadFailed) {
            Runtime.log(5, NAME, "not saving: " + STORE_FILE + " could not be read");
            return;
        }
        File file = storeFile();
        if (file == null) return;
        Properties props = new Properties();
        for (Map.Entry<String, byte[]> e : keys.entrySet())
            props.setProperty(e.getKey(), Base64.getEncoder().encodeToString(e.getValue()));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            props.store(bytes, "Refract software AndroidKeyStore");
        } catch (IOException e) {
            Runtime.log(5, NAME, "cannot serialize keys: " + e);
            return;
        }
        // Write a sibling temp file and atomically replace the store, so a crash or a failed
        // write (disk full, locked file) cannot leave a truncated store that loses every key.
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        tmp.delete();  // Stale temp from an earlier crash would otherwise block the save.
        try {
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(bytes.toByteArray());
                out.flush();
                try {
                    out.getFD().sync();
                } catch (SyncFailedException e) {
                    // Not every file system supports fsync; the data is written all the same.
                }
            }
            moveReplacing(tmp, file);
        } catch (IOException e) {
            tmp.delete();
            Runtime.log(5, NAME, "cannot write " + file + ": " + e);
        }
    }

    private static void moveReplacing(File from, File to) throws IOException {
        try {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            // File systems such as FAT and network shares cannot replace atomically.
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static synchronized void load() {
        loadLocked();
    }

    static synchronized void save() {
        loadLocked();
        saveLocked();
    }

    static synchronized boolean contains(String alias) {
        loadLocked();
        return keys.containsKey(alias);
    }

    static synchronized SecretKey getKey(String alias) {
        loadLocked();
        byte[] encoded = keys.get(alias);
        return encoded == null ? null : new SoftwareKey(alias, encoded);
    }

    static synchronized void putKey(String alias, byte[] encoded) {
        loadLocked();
        keys.put(alias, encoded);
        saveLocked();
    }

    static synchronized void deleteKey(String alias) {
        loadLocked();
        if (keys.remove(alias) != null)
            saveLocked();
    }

    static synchronized String[] aliases() {
        loadLocked();
        return keys.keySet().toArray(new String[0]);
    }

    /** An AndroidKeyStore AES key. SunJCE accepts it because it reports RAW format. */
    private static final class SoftwareKey implements SecretKey {
        private static final long serialVersionUID = 1L;

        private final String alias;
        private final byte[] encoded;

        SoftwareKey(String alias, byte[] encoded) {
            this.alias = alias;
            this.encoded = encoded;
        }

        @Override public String getAlgorithm() { return "AES"; }
        @Override public String getFormat() { return "RAW"; }
        @Override public byte[] getEncoded() { return encoded.clone(); }
        @Override public String toString() { return "SoftwareKey(" + alias + ")"; }

        @Override public boolean equals(Object o) {
            return o instanceof SoftwareKey k && alias.equals(k.alias) && Arrays.equals(encoded, k.encoded);
        }

        @Override public int hashCode() {
            return 31 * alias.hashCode() + Arrays.hashCode(encoded);
        }
    }

    private static final class ProviderImpl extends Provider {
        ProviderImpl() {
            super(NAME, "1.0", "Refract software AndroidKeyStore");
            put("KeyStore." + NAME, StoreSpi.class.getName());
            put("KeyGenerator.AES", AesKeyGeneratorSpi.class.getName());
        }
    }

    public static final class StoreSpi extends KeyStoreSpi {
        public StoreSpi() {}

        @Override public Key engineGetKey(String alias, char[] password) {
            return AndroidKeyStore.getKey(alias);
        }

        @Override public Certificate[] engineGetCertificateChain(String alias) { return null; }
        @Override public Certificate engineGetCertificate(String alias) { return null; }

        @Override public Date engineGetCreationDate(String alias) {
            return AndroidKeyStore.contains(alias) ? new Date() : null;
        }

        @Override public void engineSetKeyEntry(String alias, Key key, char[] password, Certificate[] chain)
                throws KeyStoreException {
            throw new KeyStoreException("AndroidKeyStore keys are generated, not imported");
        }

        @Override public void engineSetKeyEntry(String alias, byte[] key, Certificate[] chain)
                throws KeyStoreException {
            throw new KeyStoreException("AndroidKeyStore keys are generated, not imported");
        }

        @Override public void engineSetCertificateEntry(String alias, Certificate cert) throws KeyStoreException {
            throw new KeyStoreException("AndroidKeyStore has no certificate entries");
        }

        @Override public void engineDeleteEntry(String alias) {
            AndroidKeyStore.deleteKey(alias);
        }

        @Override public Enumeration<String> engineAliases() {
            return Collections.enumeration(Arrays.asList(AndroidKeyStore.aliases()));
        }

        @Override public boolean engineContainsAlias(String alias) {
            return AndroidKeyStore.contains(alias);
        }

        @Override public int engineSize() {
            return AndroidKeyStore.aliases().length;
        }

        @Override public boolean engineIsKeyEntry(String alias) {
            return AndroidKeyStore.contains(alias);
        }

        @Override public boolean engineIsCertificateEntry(String alias) { return false; }
        @Override public String engineGetCertificateAlias(Certificate cert) { return null; }

        @Override public void engineStore(OutputStream stream, char[] password) {
            AndroidKeyStore.save();
        }

        @Override public void engineLoad(InputStream stream, char[] password) {
            AndroidKeyStore.load();
        }

        @Override public void engineLoad(KeyStore.LoadStoreParameter param) {
            AndroidKeyStore.load();
        }
    }

    public static final class AesKeyGeneratorSpi extends KeyGeneratorSpi {
        private KeyGenParameterSpec spec;
        private int keySize = 256;
        private SecureRandom random;

        public AesKeyGeneratorSpi() {}

        @Override protected void engineInit(SecureRandom random) {
            spec = null;
            keySize = 256;
            this.random = random;
        }

        @Override protected void engineInit(int keysize, SecureRandom random) {
            if (keysize != 128 && keysize != 192 && keysize != 256)
                throw new InvalidParameterException("Unsupported AES key size: " + keysize);
            spec = null;
            keySize = keysize;
            this.random = random;
        }

        @Override protected void engineInit(AlgorithmParameterSpec params, SecureRandom random)
                throws InvalidAlgorithmParameterException {
            if (!(params instanceof KeyGenParameterSpec spec))
                throw new InvalidAlgorithmParameterException("KeyGenParameterSpec required, got " + params);
            String alias = spec.getKeystoreAlias();
            if (alias == null || alias.isEmpty())
                throw new InvalidAlgorithmParameterException("keystoreAlias must not be empty");
            int size = spec.getKeySize();
            if (size <= 0) size = 256;
            if (size != 128 && size != 192 && size != 256)
                throw new InvalidAlgorithmParameterException("Unsupported AES key size: " + size);
            this.spec = spec;
            this.keySize = size;
            this.random = random;
        }

        @Override protected SecretKey engineGenerateKey() {
            if (random == null) random = new SecureRandom();
            byte[] material = new byte[keySize / 8];
            random.nextBytes(material);
            String alias = spec == null ? null : spec.getKeystoreAlias();
            if (alias == null || alias.isEmpty())
                return new SecretKeySpec(material, "AES");
            AndroidKeyStore.putKey(alias, material);
            return new SoftwareKey(alias, material);
        }
    }
}
