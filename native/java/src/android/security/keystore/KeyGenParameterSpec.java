package android.security.keystore;

import java.math.BigInteger;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Date;
import javax.security.auth.x500.X500Principal;

/**
 * Parameters for generating a key in AndroidKeyStore.
 *
 * <p>android.jar only carries stubs whose methods return null, which makes callers such as
 * androidx.security.crypto.MasterKeys fail during class initialization (EOS SDK's keychain does
 * that at startup). This keeps the parameters so Refract's software AndroidKeyStore
 * (refract.app.AndroidKeyStore) can generate the key with the requested alias and size.
 */
public final class KeyGenParameterSpec implements AlgorithmParameterSpec {
    private final String keystoreAlias;
    private final int keySize;
    private final AlgorithmParameterSpec algorithmParameterSpec;
    private final X500Principal certificateSubject;
    private final BigInteger certificateSerialNumber;
    private final Date certificateNotBefore;
    private final Date certificateNotAfter;
    private final Date keyValidityStart;
    private final Date keyValidityForOriginationEnd;
    private final Date keyValidityForConsumptionEnd;
    private final int purposes;
    private final String[] digests;
    private final String[] encryptionPaddings;
    private final String[] signaturePaddings;
    private final String[] blockModes;
    private final boolean randomizedEncryptionRequired;
    private final boolean userAuthenticationRequired;
    private final boolean userConfirmationRequired;
    private final int userAuthenticationValidityDurationSeconds;
    private final int userAuthenticationType;
    private final boolean userPresenceRequired;
    private final byte[] attestationChallenge;
    private final boolean devicePropertiesAttestationIncluded;
    private final boolean userAuthenticationValidWhileOnBody;
    private final boolean invalidatedByBiometricEnrollment;
    private final boolean strongBoxBacked;
    private final boolean unlockedDeviceRequired;
    private final int maxUsageCount;
    private final String attestKeyAlias;

    /** Present in android.jar's stub; apps normally get a spec from {@link Builder#build()}. */
    public KeyGenParameterSpec() {
        this(new Builder());
    }

    private KeyGenParameterSpec(Builder b) {
        keystoreAlias = b.keystoreAlias;
        keySize = b.keySize;
        algorithmParameterSpec = b.algorithmParameterSpec;
        certificateSubject = b.certificateSubject;
        certificateSerialNumber = b.certificateSerialNumber;
        certificateNotBefore = b.certificateNotBefore;
        certificateNotAfter = b.certificateNotAfter;
        keyValidityStart = b.keyValidityStart;
        keyValidityForOriginationEnd = b.keyValidityForOriginationEnd;
        keyValidityForConsumptionEnd = b.keyValidityForConsumptionEnd;
        purposes = b.purposes;
        digests = b.digests == null ? null : b.digests.clone();
        encryptionPaddings = b.encryptionPaddings == null ? null : b.encryptionPaddings.clone();
        signaturePaddings = b.signaturePaddings == null ? null : b.signaturePaddings.clone();
        blockModes = b.blockModes == null ? null : b.blockModes.clone();
        randomizedEncryptionRequired = b.randomizedEncryptionRequired;
        userAuthenticationRequired = b.userAuthenticationRequired;
        userConfirmationRequired = b.userConfirmationRequired;
        userAuthenticationValidityDurationSeconds = b.userAuthenticationValidityDurationSeconds;
        userAuthenticationType = b.userAuthenticationType;
        userPresenceRequired = b.userPresenceRequired;
        attestationChallenge = b.attestationChallenge == null ? null : b.attestationChallenge.clone();
        devicePropertiesAttestationIncluded = b.devicePropertiesAttestationIncluded;
        userAuthenticationValidWhileOnBody = b.userAuthenticationValidWhileOnBody;
        invalidatedByBiometricEnrollment = b.invalidatedByBiometricEnrollment;
        strongBoxBacked = b.strongBoxBacked;
        unlockedDeviceRequired = b.unlockedDeviceRequired;
        maxUsageCount = b.maxUsageCount;
        attestKeyAlias = b.attestKeyAlias;
    }

    public String getKeystoreAlias() { return keystoreAlias; }
    public int getKeySize() { return keySize; }
    public AlgorithmParameterSpec getAlgorithmParameterSpec() { return algorithmParameterSpec; }
    public X500Principal getCertificateSubject() { return certificateSubject; }
    public BigInteger getCertificateSerialNumber() { return certificateSerialNumber; }
    public Date getCertificateNotBefore() { return certificateNotBefore; }
    public Date getCertificateNotAfter() { return certificateNotAfter; }
    public Date getKeyValidityStart() { return keyValidityStart; }
    public Date getKeyValidityForConsumptionEnd() { return keyValidityForConsumptionEnd; }
    public Date getKeyValidityForOriginationEnd() { return keyValidityForOriginationEnd; }
    public int getPurposes() { return purposes; }
    public String[] getDigests() { return digests == null ? null : digests.clone(); }
    public boolean isDigestsSpecified() { return digests != null; }
    public String[] getEncryptionPaddings() { return encryptionPaddings == null ? null : encryptionPaddings.clone(); }
    public String[] getSignaturePaddings() { return signaturePaddings == null ? null : signaturePaddings.clone(); }
    public String[] getBlockModes() { return blockModes == null ? null : blockModes.clone(); }
    public boolean isRandomizedEncryptionRequired() { return randomizedEncryptionRequired; }
    public boolean isUserAuthenticationRequired() { return userAuthenticationRequired; }
    public boolean isUserConfirmationRequired() { return userConfirmationRequired; }
    public int getUserAuthenticationValidityDurationSeconds() { return userAuthenticationValidityDurationSeconds; }
    public int getUserAuthenticationType() { return userAuthenticationType; }
    public boolean isUserPresenceRequired() { return userPresenceRequired; }
    public byte[] getAttestationChallenge() { return attestationChallenge == null ? null : attestationChallenge.clone(); }
    public boolean isDevicePropertiesAttestationIncluded() { return devicePropertiesAttestationIncluded; }
    public boolean isUserAuthenticationValidWhileOnBody() { return userAuthenticationValidWhileOnBody; }
    public boolean isInvalidatedByBiometricEnrollment() { return invalidatedByBiometricEnrollment; }
    public boolean isStrongBoxBacked() { return strongBoxBacked; }
    public boolean isUnlockedDeviceRequired() { return unlockedDeviceRequired; }
    public int getMaxUsageCount() { return maxUsageCount; }
    public String getAttestKeyAlias() { return attestKeyAlias; }

    public static final class Builder {
        private final String keystoreAlias;
        private final int purposes;
        private int keySize = -1;
        private AlgorithmParameterSpec algorithmParameterSpec;
        private X500Principal certificateSubject;
        private BigInteger certificateSerialNumber;
        private Date certificateNotBefore;
        private Date certificateNotAfter;
        private Date keyValidityStart;
        private Date keyValidityForOriginationEnd;
        private Date keyValidityForConsumptionEnd;
        private String[] digests;
        private String[] encryptionPaddings;
        private String[] signaturePaddings;
        private String[] blockModes;
        private boolean randomizedEncryptionRequired = true;
        private boolean userAuthenticationRequired;
        private boolean userConfirmationRequired;
        private int userAuthenticationValidityDurationSeconds = -1;
        private int userAuthenticationType;
        private boolean userPresenceRequired;
        private byte[] attestationChallenge;
        private boolean devicePropertiesAttestationIncluded;
        private boolean userAuthenticationValidWhileOnBody;
        private boolean invalidatedByBiometricEnrollment = true;
        private boolean strongBoxBacked;
        private boolean unlockedDeviceRequired;
        private int maxUsageCount = KeyProperties.UNRESTRICTED_USAGE_COUNT;
        private String attestKeyAlias;

        /** Present in android.jar's stub; use {@link #Builder(String, int)}. */
        public Builder() {
            keystoreAlias = "";
            purposes = KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT;
        }

        public Builder(String keystoreAlias, int purposes) {
            if (keystoreAlias == null)
                throw new NullPointerException("keystoreAlias == null");
            if (keystoreAlias.isEmpty())
                throw new IllegalArgumentException("keystoreAlias must not be empty");
            if (purposes == 0)
                throw new IllegalArgumentException("purposes must not be 0");
            this.keystoreAlias = keystoreAlias;
            this.purposes = purposes;
        }

        private static String[] copyOf(String[] values, String name) {
            if (values == null)
                throw new NullPointerException(name + " == null");
            if (values.length == 0)
                throw new IllegalArgumentException(name + " must not be empty");
            String[] copy = values.clone();
            for (String v : copy)
                if (v == null || v.isEmpty())
                    throw new IllegalArgumentException(name + " must not contain null or empty values");
            return copy;
        }

        public Builder setKeySize(int keySize) {
            if (keySize < 0)
                throw new IllegalArgumentException("keySize < 0");
            this.keySize = keySize;
            return this;
        }

        public Builder setAlgorithmParameterSpec(AlgorithmParameterSpec spec) {
            algorithmParameterSpec = spec;
            return this;
        }

        public Builder setCertificateSubject(X500Principal subject) {
            if (subject == null)
                throw new NullPointerException("subject == null");
            certificateSubject = subject;
            return this;
        }

        public Builder setCertificateSerialNumber(BigInteger serialNumber) {
            if (serialNumber == null)
                throw new NullPointerException("serialNumber == null");
            certificateSerialNumber = serialNumber;
            return this;
        }

        public Builder setCertificateNotBefore(Date date) {
            certificateNotBefore = date == null ? null : new Date(date.getTime());
            return this;
        }

        public Builder setCertificateNotAfter(Date date) {
            certificateNotAfter = date == null ? null : new Date(date.getTime());
            return this;
        }

        public Builder setKeyValidityStart(Date startDate) {
            keyValidityStart = startDate == null ? null : new Date(startDate.getTime());
            return this;
        }

        public Builder setKeyValidityEnd(Date endDate) {
            setKeyValidityForOriginationEnd(endDate);
            setKeyValidityForConsumptionEnd(endDate);
            return this;
        }

        public Builder setKeyValidityForOriginationEnd(Date endDate) {
            keyValidityForOriginationEnd = endDate == null ? null : new Date(endDate.getTime());
            return this;
        }

        public Builder setKeyValidityForConsumptionEnd(Date endDate) {
            keyValidityForConsumptionEnd = endDate == null ? null : new Date(endDate.getTime());
            return this;
        }

        public Builder setDigests(String... digests) {
            this.digests = copyOf(digests, "digests");
            return this;
        }

        public Builder setEncryptionPaddings(String... paddings) {
            encryptionPaddings = copyOf(paddings, "encryptionPaddings");
            return this;
        }

        public Builder setSignaturePaddings(String... paddings) {
            signaturePaddings = copyOf(paddings, "signaturePaddings");
            return this;
        }

        public Builder setBlockModes(String... blockModes) {
            this.blockModes = copyOf(blockModes, "blockModes");
            return this;
        }

        public Builder setRandomizedEncryptionRequired(boolean required) {
            randomizedEncryptionRequired = required;
            return this;
        }

        public Builder setUserAuthenticationRequired(boolean required) {
            userAuthenticationRequired = required;
            return this;
        }

        public Builder setUserConfirmationRequired(boolean required) {
            userConfirmationRequired = required;
            return this;
        }

        public Builder setUserAuthenticationValidityDurationSeconds(int seconds) {
            if (seconds < -1)
                throw new IllegalArgumentException("seconds must be -1 or larger");
            userAuthenticationValidityDurationSeconds = seconds;
            return this;
        }

        public Builder setUserAuthenticationParameters(int timeout, int type) {
            if (timeout < 0 && timeout != -1)
                throw new IllegalArgumentException("timeout must be >= 0 or -1");
            userAuthenticationValidityDurationSeconds = timeout;
            userAuthenticationType = type;
            userAuthenticationRequired = true;
            return this;
        }

        public Builder setUserPresenceRequired(boolean required) {
            userPresenceRequired = required;
            return this;
        }

        public Builder setAttestationChallenge(byte[] attestationChallenge) {
            if (attestationChallenge == null)
                throw new NullPointerException("attestationChallenge == null");
            this.attestationChallenge = attestationChallenge.clone();
            return this;
        }

        public Builder setDevicePropertiesAttestationIncluded(boolean included) {
            devicePropertiesAttestationIncluded = included;
            return this;
        }

        public Builder setUserAuthenticationValidWhileOnBody(boolean remainsValid) {
            userAuthenticationValidWhileOnBody = remainsValid;
            return this;
        }

        public Builder setInvalidatedByBiometricEnrollment(boolean invalidate) {
            invalidatedByBiometricEnrollment = invalidate;
            return this;
        }

        public Builder setIsStrongBoxBacked(boolean isStrongBoxBacked) {
            strongBoxBacked = isStrongBoxBacked;
            return this;
        }

        public Builder setUnlockedDeviceRequired(boolean unlockedDeviceRequired) {
            this.unlockedDeviceRequired = unlockedDeviceRequired;
            return this;
        }

        public Builder setMaxUsageCount(int maxUsageCount) {
            if (maxUsageCount == 0)
                throw new IllegalArgumentException("maxUsageCount is 0");
            if (maxUsageCount < KeyProperties.UNRESTRICTED_USAGE_COUNT)
                throw new IllegalArgumentException("maxUsageCount is less than -1");
            this.maxUsageCount = maxUsageCount;
            return this;
        }

        public Builder setAttestKeyAlias(String alias) {
            attestKeyAlias = alias;
            return this;
        }

        public KeyGenParameterSpec build() {
            return new KeyGenParameterSpec(this);
        }
    }
}
