package com.dharti360.api.operator.view;

import com.dharti360.api.profile.view.ContactInput;
import java.util.List;

public record OperatorProfileInput(ContactInput contact, List<String> equipmentTypes, Integer yearsExperience) {}
