package com.campusoverflow.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.campusoverflow.identity.domain.PasswordHasher;
import com.campusoverflow.identity.domain.User;
import com.campusoverflow.identity.domain.UserRepository;
import com.campusoverflow.shared.audit.AuditTrail;
import com.campusoverflow.shared.domain.BusinessRuleException;
import com.campusoverflow.shared.domain.ForbiddenException;
import com.campusoverflow.shared.event.IntegrationEvent;
import com.campusoverflow.shared.event.IntegrationEventPublisher;
import com.campusoverflow.shared.page.PageRequest;
import com.campusoverflow.shared.page.PageResult;
import com.campusoverflow.shared.security.Actor;
import com.campusoverflow.shared.security.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** B12-2 角色变更：原因必填、留痕内容、权限前置。 */
class AdminUserServiceRoleChangeTest {

    private static final Instant NOW = Instant.parse("2026-12-09T08:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final Actor ADMIN = new Actor(1L, "管理员", Role.ADMIN);
    private static final Actor TEACHER = new Actor(9L, "老师", Role.TEACHER);

    @Test
    void 原因为空时拒绝且不改角色不留审计() {
        Fixture f = new Fixture();
        f.repo.put(student(7L));

        assertThatThrownBy(() -> f.service.changeRole(ADMIN, 7L, Role.TEACHER, "   "))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("ID-1018");

        assertThat(f.repo.db.get(7L).role()).isEqualTo(Role.STUDENT);
        assertThat(f.audit.records).isEmpty();
    }

    @Test
    void 原因缺失时拒绝() {
        Fixture f = new Fixture();
        f.repo.put(student(7L));

        assertThatThrownBy(() -> f.service.changeRole(ADMIN, 7L, Role.TEACHER, null))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("ID-1018");
    }

    @Test
    void 原因超长时拒绝() {
        Fixture f = new Fixture();
        f.repo.put(student(7L));

        assertThatThrownBy(() -> f.service.changeRole(ADMIN, 7L, Role.TEACHER, "因".repeat(201)))
                .isInstanceOf(BusinessRuleException.class)
                .extracting(e -> ((BusinessRuleException) e).code())
                .isEqualTo("ID-1018");
    }

    @Test
    void 正常变更时把原因写进审计() {
        Fixture f = new Fixture();
        f.repo.put(student(7L));

        f.service.changeRole(ADMIN, 7L, Role.TEACHER, "  课程助教转正，教务备案  ");

        assertThat(f.repo.db.get(7L).role()).isEqualTo(Role.TEACHER);
        assertThat(f.audit.records).hasSize(1);
        AuditRecord record = f.audit.records.get(0);
        assertThat(record.action()).isEqualTo("ROLE_CHANGED");
        assertThat(record.actorId()).isEqualTo(1L);
        assertThat(record.targetType()).isEqualTo("USER");
        assertThat(record.targetId()).isEqualTo("7");
        assertThat(record.detail()).isEqualTo("STUDENT -> TEACHER：课程助教转正，教务备案");
    }

    @Test
    void 非管理员不能改角色() {
        Fixture f = new Fixture();
        f.repo.put(student(7L));

        assertThatThrownBy(() -> f.service.changeRole(TEACHER, 7L, Role.ADMIN, "给自己提权"))
                .isInstanceOf(ForbiddenException.class);

        assertThat(f.repo.db.get(7L).role()).isEqualTo(Role.STUDENT);
        assertThat(f.audit.records).isEmpty();
    }

    private static User student(long id) {
        User user = User.register("2024117" + id, "学生" + id, "s" + id + "@campus.edu.cn", "hash",
                "计算机学院", "2411", NOW.minusSeconds(3600));
        user.assignId(id);
        return user;
    }

    private record AuditRecord(String action, Long actorId, String targetType, String targetId, String detail) {
    }

    private static final class Fixture {

        private final FakeUserRepository repo = new FakeUserRepository();
        private final FakeAuditTrail audit = new FakeAuditTrail();
        private final AdminUserService service =
                new AdminUserService(repo, new NoopHasher(), new NoopPublisher(), audit, CLOCK);
    }

    private static final class NoopPublisher implements IntegrationEventPublisher {

        @Override
        public void publish(IntegrationEvent event) {
            // 角色变更不发布集成事件，本用例不关心
        }
    }

    private static final class NoopHasher implements PasswordHasher {

        @Override
        public String hash(String raw) {
            return "hash";
        }

        @Override
        public boolean matches(String raw, String hash) {
            return false;
        }
    }

    private static final class FakeUserRepository implements UserRepository {

        private final Map<Long, User> db = new LinkedHashMap<>();

        void put(User user) {
            db.put(user.id(), user);
        }

        @Override
        public Optional<User> findById(long id) {
            return Optional.ofNullable(db.get(id));
        }

        @Override
        public Optional<User> findByUsername(String username) {
            return db.values().stream().filter(u -> u.username().equals(username)).findFirst();
        }

        @Override
        public Optional<User> findByDisplayName(String displayName) {
            return db.values().stream().filter(u -> u.displayName().equals(displayName)).findFirst();
        }

        @Override
        public boolean existsByUsername(String username) {
            return findByUsername(username).isPresent();
        }

        @Override
        public boolean existsByDisplayName(String displayName) {
            return findByDisplayName(displayName).isPresent();
        }

        @Override
        public boolean existsByEmail(String email) {
            return false;
        }

        @Override
        public List<User> findAllById(Collection<Long> ids) {
            return ids.stream().map(db::get).filter(java.util.Objects::nonNull).toList();
        }

        @Override
        public PageResult<User> findByVerified(boolean verified, PageRequest page) {
            return PageResult.empty(page.page(), page.size());
        }

        @Override
        public User save(User user) {
            db.put(user.id(), user);
            return user;
        }
    }

    private static final class FakeAuditTrail implements AuditTrail {

        private final List<AuditRecord> records = new ArrayList<>();

        @Override
        public void record(String action, Long actorId, String targetType, String targetId, String detail) {
            records.add(new AuditRecord(action, actorId, targetType, targetId, detail));
        }
    }
}
