package com.campusoverflow.reputation.application;

import com.campusoverflow.reputation.api.ReputationApi;
import com.campusoverflow.reputation.api.ReputationSummary;
import com.campusoverflow.reputation.domain.ReputationAccount;
import com.campusoverflow.reputation.domain.ReputationAccountRepository;
import com.campusoverflow.reputation.domain.ReputationReason;
import com.campusoverflow.shared.domain.BusinessRuleException;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReputationApiImpl implements ReputationApi {

    private final ReputationAccountRepository accounts;
    private final ReputationLedgerService ledger;

    public ReputationApiImpl(ReputationAccountRepository accounts, ReputationLedgerService ledger) {
        this.accounts = accounts;
        this.ledger = ledger;
    }

    @Override
    public ReputationSummary summary(long userId) {
        int reputation = accounts.findByUserId(userId).map(ReputationAccount::reputation).orElse(0);
        return new ReputationSummary(userId, reputation);
    }

    @Override
    public Map<Long, Integer> reputations(Collection<Long> userIds) {
        return accounts.findAllByUserId(userIds).stream()
                .collect(Collectors.toMap(ReputationAccount::userId, ReputationAccount::reputation));
    }

    @Override
    public int availablePoints(long userId) {
        return accounts.findByUserId(userId).map(ReputationAccount::availablePoints).orElse(0);
    }

    /**
     * 消费积分：先查余额、再经账本记一笔 POINTS 负向流水（余额与流水同事务，幂等 by commandId）。
     * 重新 honors 账本不变量「余额 = 流水之和」，不用直接改账户余额。
     */
    @Override
    @Transactional
    public boolean consumePoints(long userId, int points, String commandId, String refType, long refId) {
        if (points <= 0) {
            throw new BusinessRuleException("REP-1004", "扣减积分必须为正整数");
        }
        if (ledger.exists(commandId, userId, ReputationReason.AI_GENERATION_SPENT)) {
            return false;
        }
        ReputationAccount account = accounts.findByUserId(userId).orElse(null);
        if (account == null || account.availablePoints() < points) {
            throw new BusinessRuleException("REP-1002", "可用积分不足，无法生成 AI 参考");
        }
        return ledger.record(userId, commandId, ReputationReason.AI_GENERATION_SPENT, -points, refType, refId);
    }
}
