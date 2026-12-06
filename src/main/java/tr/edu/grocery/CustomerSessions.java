package tr.edu.grocery;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

final class CustomerSessions {
    static final Duration LIFETIME = Duration.ofHours(2);
    private static final int MAX_SESSIONS = 256;
    private static final int PASSWORD_ITERATIONS = 600_000;
    private static final HexFormat HEX = HexFormat.of();
    private static final Map<String, Account> ACCOUNTS = Map.of(
            "demo-ada", new Account("customer-ada", "demo-ada",
                    "ae4b1fcad94fd7370d214cdbb5d8a152",
                    "7362463bf04528f9096943c1cb2aec075f5dfe7151a283c1f3bb2669bd8ae40e"),
            "demo-bora", new Account("customer-bora", "demo-bora",
                    "ef5980fa9f9d63e1cc0f2eb2c0766a71",
                    "1add4cbef54d88aaabab92acb67651c3252feacdf43228d05d239d14c3d9b2b1"));
    private static final Account DUMMY_ACCOUNT = ACCOUNTS.get("demo-ada");

    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Session> active = new LinkedHashMap<>();

    CustomerSessions(Clock clock) {
        this.clock = clock;
    }

    record Customer(String id, String username) {
    }

    record SignIn(String token, Customer customer) {
    }

    private record Account(String id, String username, String salt, String passwordHash) {
    }

    private record Session(Customer customer, Instant expiresAt) {
    }

    Optional<SignIn> signIn(String username, String password, String replacedToken) {
        Account account = ACCOUNTS.get(username);
        Account checked = account == null ? DUMMY_ACCOUNT : account;
        boolean matches = MessageDigest.isEqual(HEX.parseHex(checked.passwordHash()),
                passwordHash(password, checked.salt()));
        if (!matches || account == null) {
            return Optional.empty();
        }
        return Optional.of(start(new Customer(account.id(), account.username()), replacedToken));
    }

    private synchronized SignIn start(Customer customer, String replacedToken) {
        Instant now = clock.instant();
        active.remove(replacedToken);
        active.values().removeIf(session -> !now.isBefore(session.expiresAt()));
        if (active.size() >= MAX_SESSIONS) {
            active.remove(active.keySet().iterator().next());
        }
        byte[] bytes = new byte[32];
        String token;
        do {
            random.nextBytes(bytes);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        } while (active.containsKey(token));
        active.put(token, new Session(customer, now.plus(LIFETIME)));
        return new SignIn(token, customer);
    }

    synchronized Optional<Customer> find(String token) {
        Session session = active.get(token);
        if (session == null) {
            return Optional.empty();
        }
        if (!clock.instant().isBefore(session.expiresAt())) {
            active.remove(token);
            return Optional.empty();
        }
        return Optional.of(session.customer());
    }

    synchronized void signOut(String token) {
        active.remove(token);
    }

    private static byte[] passwordHash(String password, String salt) {
        var key = new PBEKeySpec(password.toCharArray(), HEX.parseHex(salt), PASSWORD_ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not verify demo credentials", exception);
        } finally {
            key.clearPassword();
        }
    }
}
