package odyssey.net;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import odyssey.Brand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpdateTest {
    @Test void approvalIsRequiredForTheOfferedVersionAndOffAlwaysWins() {
        var updates = new Update.Switch();
        assertTrue(updates.allowed("When I quit", "1.1"));
        assertFalse(updates.allowed("Ask first", "1.1"));
        updates.accept("1.1");
        assertTrue(updates.allowed("Ask first", "1.1"));
        assertFalse(updates.allowed("Ask first", "1.2"));
        assertFalse(updates.allowed("Off", "1.1"));
    }

    @Test void firstOptInStartsExactlyOneWorker() {
        var updates = new Update.Switch();
        assertFalse(updates.start(false));
        assertTrue(updates.start(true));
        assertFalse(updates.start(true));
        assertFalse(updates.start(false));
        assertFalse(updates.enabled());
        assertFalse(updates.start(true));
        assertTrue(updates.enabled());
    }

    @Test void signedVersionBoundAtomicReplacement(@TempDir Path temp) throws Exception {
        var pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var key = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        var root = "https://github.com/example/project/releases/";
        Path target = Files.writeString(temp.resolve("test.jar"), "old");
        Path stage = temp.resolve("test.part");
        var updater = new Update(target, "26.4.1", root, key, (id, value) -> true);
        String meta = """
            {"id":"%s","version":"2.0.0","environment":"client","depends":{"java":">=25","minecraft":"~26.4","fabricloader":"*","fabric-api":"*"}}
            """.formatted(Brand.ID);
        byte[] raw = meta.getBytes(StandardCharsets.UTF_8);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(stage))) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(raw);
        }
        byte[] fields = """
            format=1
            url=%sdownload/v2.0.0/%s-26.4.1.jar
            version=2.0.0
            size=%d
            sha256=%s
            metadataSha256=%s
            requires.minecraft=~26.4
            requires.fabricloader=*
            requires.fabric-api=*
            requires.java=>=25
            """.formatted(root, Brand.ID, Files.size(stage), Install.hash(stage), Install.digest(raw)).getBytes(StandardCharsets.UTF_8);
        var signer = Signature.getInstance("Ed25519");
        signer.initSign(pair.getPrivate());
        signer.update(fields);
        byte[] signature = signer.sign();
        var release = updater.verify(fields, signature);
        updater.validate(stage, release);
        assertThrows(Exception.class, () -> new Update(target, "1.21.11", root, key, (id, value) -> true).verify(fields, signature));
        assertThrows(Exception.class, () -> new Update(target, "26.4.1", root, key, (id, value) -> false).verify(fields, signature));
        signature[0] ^= 1;
        assertThrows(Exception.class, () -> updater.signed(fields, signature));
        assertTrue(updater.blocked(fields));
        assertFalse(updater.blocked("version=2.0.1".getBytes(StandardCharsets.UTF_8)));
        assertFalse(new Update(target, "26.4.1", root, key, (id, value) -> true).blocked(fields));
        assertEquals(60, Update.retry(0));
        assertEquals(120, Update.retry(60));
        assertEquals(3600, Update.retry(3200));
        assertEquals(3600, Update.retry(3600));
        byte[] good = Files.readAllBytes(stage);
        Files.writeString(stage, "changed");
        assertThrows(Exception.class, () -> updater.validate(stage, release));
        String old = Install.hash(target);
        assertThrows(Exception.class, () -> Install.swap(target, stage, old, release.hash()));
        assertEquals("old", Files.readString(target));
        Files.write(stage, good);
        Install.swap(target, stage, old, release.hash());
        assertEquals(release.hash(), Install.hash(target));
        assertNull(new Update(target, "26.4.1", "", "", (id, value) -> true).check(version -> true));
    }
}
