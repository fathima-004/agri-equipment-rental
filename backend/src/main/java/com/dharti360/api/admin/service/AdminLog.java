package com.dharti360.api.admin.service;

import com.dharti360.api.admin.model.AdminAction;
import com.dharti360.api.admin.repository.AdminActionRepository;
import com.dharti360.api.admin.view.AdminViews.ActionRow;
import com.dharti360.api.login.view.AccountView;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class AdminLog {
    private final AdminActionRepository actions;

    public AdminLog(AdminActionRepository actions) { this.actions = actions; }

    public void record(AccountView actor, String action, String target, String before, String after, String note) {
        actions.save(new AdminAction(actor.id(), actor.name(), action, target, before, after, note));
    }

    public List<ActionRow> recent() { return actions.findTop300ByOrderByHappenedAtDescIdDesc().stream().map(AdminLog::row).toList(); }

    public List<ActionRow> of(String action, String target) {
        return actions.findByActionAndTargetOrderByHappenedAtDescIdDesc(action, target).stream().map(AdminLog::row).toList();
    }

    static ActionRow row(AdminAction a) {
        return new ActionRow(a.getId(), a.getActorName(), a.getAction(), a.getTarget(), a.getBeforeValue(), a.getAfterValue(),
                a.getNote(), a.getHappenedAt());
    }
}
