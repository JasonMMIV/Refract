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
import java.security.GeneralSecurityException;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyPairGeneratorSpi;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.KeyStoreSpi;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.SignatureException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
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
 *
 * <p>RSA key pairs (used by apps such as AmazeXR's DeviceKey for a login device key) are
 * generated with the JVM's RSA provider and stored as PKCS#8/X.509 bytes; the private key is
 * handed to SunJCE for RSA/ECB/PKCS1Padding decryption and the public key is returned through a
 * minimal Certificate wrapper.
 */
public final class AndroidKeyStore {
    public static final String NAME = "AndroidKeyStore";

    private static final String STORE_FILE = "refract-keystore.properties";
    private static final String RSA_PRIV_SUFFIX = ".rsa.priv";
    private static final String RSA_PUB_SUFFIX = ".rsa.pub";
    private static final Map<String, byte[]> keys = new HashMap<>();
    // RSA key pairs (e.g. AmazeXR's az_device_rsa login key): PKCS#8 private key, X.509 public key.
    private static final Map<String, RsaKeyEntry> rsaKeys = new HashMap<>();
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
        for (String name : props.stringPropertyNames()) {
            if (name.endsWith(RSA_PRIV_SUFFIX) || name.endsWith(RSA_PUB_SUFFIX))
                continue;
            try {
                keys.put(name, Base64.getDecoder().decode(props.getProperty(name)));
            } catch (IllegalArgumentException e) {
                Runtime.log(5, NAME, "ignoring malformed key " + name + " in " + file);
            }
        }
        for (String name : props.stringPropertyNames()) {
            if (!name.endsWith(RSA_PRIV_SUFFIX)) continue;
            String alias = name.substring(0, name.length() - RSA_PRIV_SUFFIX.length());
            String pub = props.getProperty(alias + RSA_PUB_SUFFIX);
            if (pub == null) {
                Runtime.log(5, NAME, "ignoring RSA key " + alias + " without a public key in " + file);
                continue;
            }
            try {
                rsaKeys.put(alias, new RsaKeyEntry(Base64.getDecoder().decode(props.getProperty(name)),
                        Base64.getDecoder().decode(pub)));
            } catch (IllegalArgumentException e) {
                Runtime.log(5, NAME, "ignoring malformed RSA key " + alias + " in " + file);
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
        for (Map.Entry<String, RsaKeyEntry> e : rsaKeys.entrySet()) {
            props.setProperty(e.getKey() + RSA_PRIV_SUFFIX, Base64.getEncoder().encodeToString(e.getValue().privateKey));
            props.setProperty(e.getKey() + RSA_PUB_SUFFIX, Base64.getEncoder().encodeToString(e.getValue().publicKey));
        }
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
        return keys.containsKey(alias) || rsaKeys.containsKey(alias);
    }

    static synchronized Key getKey(String alias) {
        loadLocked();
        byte[] encoded = keys.get(alias);
        if (encoded != null)
            return new SoftwareKey(alias, encoded);
        RsaKeyEntry rsa = rsaKeys.get(alias);
        return rsa == null ? null : rsa.getPrivateKey();
    }

    static synchronized Certificate getCertificate(String alias) {
        loadLocked();
        RsaKeyEntry rsa = rsaKeys.get(alias);
        return rsa == null ? null : rsa.getCertificate(alias);
    }

    static synchronized void putKey(String alias, byte[] encoded) {
        loadLocked();
        keys.put(alias, encoded);
        saveLocked();
    }

    static synchronized void putRsaKey(String alias, byte[] privateKey, byte[] publicKey) {
        loadLocked();
        rsaKeys.put(alias, new RsaKeyEntry(privateKey, publicKey));
        saveLocked();
    }

    static synchronized void deleteKey(String alias) {
        loadLocked();
        boolean removed = keys.remove(alias) != null;
        removed |= rsaKeys.remove(alias) != null;
        if (removed)
            saveLocked();
    }

    static synchronized String[] aliases() {
        loadLocked();
        ArrayList<String> all = new ArrayList<>(keys.keySet());
        for (String alias : rsaKeys.keySet())
            if (!keys.containsKey(alias)) all.add(alias);
        return all.toArray(new String[0]);
    }

    /** A persisted RSA key pair. */
    private static final class RsaKeyEntry {
        final byte[] privateKey;  // PKCS#8
        final byte[] publicKey;   // X.509 SubjectPublicKeyInfo

        RsaKeyEntry(byte[] privateKey, byte[] publicKey) {
            this.privateKey = privateKey.clone();
            this.publicKey = publicKey.clone();
        }

        PrivateKey getPrivateKey() {
            try {
                return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(privateKey));
            } catch (GeneralSecurityException e) {
                Runtime.log(5, NAME, "cannot load RSA private key: " + e);
                return null;
            }
        }

        Certificate getCertificate(String alias) {
            try {
                PublicKey key = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(publicKey));
                return new SoftwareCertificate(alias, key, publicKey);
            } catch (GeneralSecurityException e) {
                Runtime.log(5, NAME, "cannot load RSA public key " + alias + ": " + e);
                return null;
            }
        }
    }

    /** Certificate wrapper for a generated RSA key: callers only need getPublicKey(). */
    private static final class SoftwareCertificate extends Certificate {
        private static final long serialVersionUID = 1L;

        private final String alias;
        private final PublicKey publicKey;
        private final byte[] encodedPublicKey;

        SoftwareCertificate(String alias, PublicKey publicKey, byte[] encodedPublicKey) {
            super("X.509");
            this.alias = alias;
            this.publicKey = publicKey;
            this.encodedPublicKey = encodedPublicKey.clone();
        }

        @Override public byte[] getEncoded() { return encodedPublicKey.clone(); }
        @Override public PublicKey getPublicKey() { return publicKey; }
        @Override public String toString() { return "SoftwareCertificate(" + alias + ")"; }

        @Override public void verify(PublicKey key) throws CertificateException, NoSuchAlgorithmException,
                InvalidKeyException, NoSuchProviderException, SignatureException {
            throw new CertificateException("software AndroidKeyStore certificate has no signature");
        }

        @Override public void verify(PublicKey key, String sigProvider) throws CertificateException,
                NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException {
            throw new CertificateException("software AndroidKeyStore certificate has no signature");
        }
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
            put("KeyPairGenerator.RSA", RsaKeyPairGeneratorSpi.class.getName());
        }
    }

    public static final class StoreSpi extends KeyStoreSpi {
        public StoreSpi() {}

        @Override public Key engineGetKey(String alias, char[] password) {
            return AndroidKeyStore.getKey(alias);
        }

        @Override public Certificate[] engineGetCertificateChain(String alias) {
            Certificate cert = AndroidKeyStore.getCertificate(alias);
            return cert == null ? null : new Certificate[] {cert};
        }

        @Override public Certificate engineGetCertificate(String alias) {
            return AndroidKeyStore.getCertificate(alias);
        }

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

    public static final class RsaKeyPairGeneratorSpi extends KeyPairGeneratorSpi {
        private KeyGenParameterSpec spec;
        private int keySize = 2048;
        private SecureRandom random;

        public RsaKeyPairGeneratorSpi() {}

        @Override public void initialize(int keysize, SecureRandom random) {
            if (keysize < 512 || keysize > 8192)
                throw new InvalidParameterException("Unsupported RSA key size: " + keysize);
            spec = null;
            keySize = keysize;
            this.random = random;
        }

        @Override public void initialize(AlgorithmParameterSpec params, SecureRandom random)
                throws InvalidAlgorithmParameterException {
            if (!(params instanceof KeyGenParameterSpec spec))
                throw new InvalidAlgorithmParameterException("KeyGenParameterSpec required, got " + params);
            String alias = spec.getKeystoreAlias();
            if (alias == null || alias.isEmpty())
                throw new InvalidAlgorithmParameterException("keystoreAlias must not be empty");
            int size = spec.getKeySize();
            if (size <= 0) size = 2048;
            if (size < 512 || size > 8192)
                throw new InvalidAlgorithmParameterException("Unsupported RSA key size: " + size);
            this.spec = spec;
            keySize = size;
            this.random = random;
        }

        @Override public KeyPair generateKeyPair() {
            try {
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(keySize, random != null ? random : new SecureRandom());
                KeyPair pair = generator.generateKeyPair();
                String alias = spec == null ? null : spec.getKeystoreAlias();
                if (alias != null && !alias.isEmpty()) {
                    byte[] privateKey = pair.getPrivate().getEncoded();
                    byte[] publicKey = pair.getPublic().getEncoded();
                    if (privateKey == null || publicKey == null)
                        throw new IllegalStateException("RSA provider returned unencoded keys");
                    AndroidKeyStore.putRsaKey(alias, privateKey, publicKey);
                }
                return pair;
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("RSA key generation unavailable", e);
            }
        }
    }
}
