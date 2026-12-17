import java.nio.file.*;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

// JDK 21 source launcher. Format: 12-byte nonce, ciphertext, 16-byte authentication tag.
class EngineSeal {
    public static void main(String[] args) throws Exception {
        boolean seal = switch (args[0]) {
            case "seal" -> true;
            case "open" -> false;
            default -> throw new IllegalArgumentException("Expected seal or open");
        };
        byte[] key = Base64.getDecoder().decode(Files.readString(Path.of(args[1])).strip());
        if (key.length != 32) throw new IllegalArgumentException("Expected 32-byte AES key");
        byte[] data = Files.readAllBytes(Path.of(args[2]));
        if (!seal && data.length < 28) throw new IllegalArgumentException("Truncated AAR");
        byte[] nonce = new byte[12];
        if (seal) new SecureRandom().nextBytes(nonce);
        else System.arraycopy(data, 0, nonce, 0, nonce.length);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(seal ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        int offset = seal ? 0 : nonce.length;
        byte[] result = cipher.doFinal(data, offset, data.length - offset);
        try (var out = Files.newOutputStream(Path.of(args[3]), StandardOpenOption.CREATE_NEW)) {
            if (seal) out.write(nonce);
            out.write(result);
        }
    }
}
