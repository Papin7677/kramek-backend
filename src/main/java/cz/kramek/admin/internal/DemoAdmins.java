package cz.kramek.admin.internal;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the admins at startup from settings, so no password hash ever sits in a migration. */
@Component
@Profile({"dev", "demo"})
class DemoAdmins implements ApplicationRunner {
    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final Environment env;

    DemoAdmins(JdbcClient jdbc, PasswordEncoder encoder, Environment env) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.env = env;
    }

    @Override
    public void run(ApplicationArguments args) {
        upsert(env.getProperty("kramek.demo.admin-email", "admin@kramek.example"),
            env.getProperty("kramek.demo.admin-password", "change-me-now"), "ADMIN");   // the demo profile has no default
        upsert("demo@kramek.example", "demo", "ADMIN_READONLY");
    }

    private void upsert(String email, String password, String role) {
        jdbc.sql("""
            insert into app_user (email, password_hash, role) values (?, ?, ?)
            on conflict (email) do update set password_hash = excluded.password_hash, role = excluded.role
            """).params(email, encoder.encode(password), role).update();
    }
}
