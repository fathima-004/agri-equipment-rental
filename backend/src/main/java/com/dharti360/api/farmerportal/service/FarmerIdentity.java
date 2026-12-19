package com.dharti360.api.farmerportal.service;

import com.dharti360.api.farmer.model.Farmer;
import com.dharti360.api.farmer.repository.FarmerRepository;
import com.dharti360.api.farmerportal.model.PortalLink;
import com.dharti360.api.farmerportal.repository.PortalLinkRepository;
import com.dharti360.api.login.view.AccountView;
import com.dharti360.api.tempdata.model.TempFarmer;
import com.dharti360.api.tempdata.repository.TempFarmerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;

/**
 * The signed-in farmer as the booking and payment tables know them (a temp_farmers id). Linked by account,
 * never by phone number: a phone typed into a profile is not verified, so it must not unlock someone's records.
 */
@Component
public class FarmerIdentity {
    public record Me(String id, String phone, String language) {}

    private final FarmerRepository farmers;
    private final PortalLinkRepository links;
    private final TempFarmerRepository tempFarmers;
    private final TransactionTemplate tx;

    public FarmerIdentity(FarmerRepository farmers, PortalLinkRepository links, TempFarmerRepository tempFarmers,
                          PlatformTransactionManager transactions) {
        this.farmers = farmers; this.links = links; this.tempFarmers = tempFarmers; this.tx = new TransactionTemplate(transactions);
    }

    /** Empty until the farmer books or complains for the first time. */
    public Optional<Me> find(AccountView account) {
        Farmer farmer = farmer(account);
        return links.findById(farmer.getFarmerId()).map(link -> me(link, farmer));
    }

    /** Creates the link on first use; needs a complete profile (phone and village). */
    public Me require(AccountView account) {
        Farmer farmer = farmer(account);
        Optional<PortalLink> link = links.findById(farmer.getFarmerId());
        if (link.isPresent()) return me(link.get(), farmer);
        if (!farmer.isComplete()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Complete your profile (phone and village) first.");
        return me(create(account, farmer), farmer);
    }

    public boolean profileComplete(AccountView account) { return farmer(account).isComplete(); }

    private synchronized PortalLink create(AccountView account, Farmer farmer) {
        return tx.execute(status -> links.findById(farmer.getFarmerId()).orElseGet(() -> {
            String id = "W" + farmer.getFarmerId();
            String village = farmer.getVillage().length() > 60 ? farmer.getVillage().substring(0, 60) : farmer.getVillage();
            if (!tempFarmers.existsById(id)) tempFarmers.save(new TempFarmer(id, account.name(), account.name(), farmer.getPhone(), village));
            return links.save(new PortalLink(farmer.getFarmerId(), id));
        }));
    }

    private Farmer farmer(AccountView account) {
        return farmers.findByAccountId(account.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Farmer profile not found."));
    }

    private static Me me(PortalLink link, Farmer farmer) {
        String lang = farmer.getPreferredLanguage();
        return new Me(link.getTempFarmerId(), farmer.getPhone(), "hi".equals(lang) || "ml".equals(lang) ? lang : "en");
    }
}
