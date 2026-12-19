package com.dharti360.api.farmerportal.service;

import com.dharti360.api.farmer.model.Farmer;
import com.dharti360.api.farmer.repository.FarmerRepository;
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
    private final TempFarmerRepository tempFarmers;
    private final TransactionTemplate tx;

    public FarmerIdentity(FarmerRepository farmers, TempFarmerRepository tempFarmers,
                          PlatformTransactionManager transactions) {
        this.farmers = farmers; this.tempFarmers = tempFarmers; this.tx = new TransactionTemplate(transactions);
    }

    /** Empty until the farmer books or complains for the first time. */
    public Optional<Me> find(AccountView account) {
        Farmer farmer = farmer(account);
        return tempFarmers.findByAppFarmerId(farmer.getFarmerId()).map(row -> me(row, farmer));
    }

    /** Creates the link on first use; needs a complete profile (phone and village). */
    public Me require(AccountView account) {
        Farmer farmer = farmer(account);
        Optional<TempFarmer> row = tempFarmers.findByAppFarmerId(farmer.getFarmerId());
        if (row.isPresent()) return me(row.get(), farmer);
        if (!farmer.isComplete()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Complete your profile (phone and village) first.");
        return me(create(farmer), farmer);
    }

    public boolean profileComplete(AccountView account) { return farmer(account).isComplete(); }

    /** Adds the app farmer to the register: only the link is stored, the details stay in their profile. */
    private synchronized TempFarmer create(Farmer farmer) {
        return tx.execute(status -> tempFarmers.findByAppFarmerId(farmer.getFarmerId())
                .orElseGet(() -> tempFarmers.saveAndFlush(TempFarmer.linkedTo(farmer.getFarmerId(), "W" + farmer.getFarmerId()))));
    }

    private Farmer farmer(AccountView account) {
        return farmers.findByAccountId(account.id())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Farmer profile not found."));
    }

    private static Me me(TempFarmer link, Farmer farmer) {
        String lang = farmer.getPreferredLanguage();
        return new Me(link.getId(), farmer.getPhone(), "hi".equals(lang) || "ml".equals(lang) ? lang : "en");
    }
}
