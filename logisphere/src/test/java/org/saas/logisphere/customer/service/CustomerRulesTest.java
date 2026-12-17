package org.saas.logisphere.customer.service;

import org.junit.jupiter.api.Test;
import org.saas.logisphere.customer.infrastructure.entity.Customer;
import org.saas.logisphere.customer.infrastructure.entity.CustomerType;
import org.saas.logisphere.customer.infrastructure.entity.OrganizationRole;
import org.saas.logisphere.shared.domain.DomainException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CustomerRulesTest {

    private final CustomerValidator rules = new CustomerValidator();

    @Test
    void moroccanIceHas15Digits() {
        assertThat(rules.normalizeTaxId(" 001234567000089 ", "MA")).isEqualTo("001234567000089");
        assertThatThrownBy(() -> rules.normalizeTaxId("12345", "MA")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> rules.normalizeTaxId(null, "MA")).isInstanceOf(DomainException.class);
    }

    @Test
    void foreignTaxIdIsNormalized() {
        assertThat(rules.normalizeTaxId("fr12345678901", "FR")).isEqualTo("FR12345678901");
    }

    @Test
    void billingEmailIsOptionalButValid() {
        assertThat(rules.normalizeBillingEmail(null)).isNull();
        assertThat(rules.normalizeBillingEmail(" Compta@Societe.MA ")).isEqualTo("compta@societe.ma");
        assertThatThrownBy(() -> rules.normalizeBillingEmail("compta")).isInstanceOf(DomainException.class);
    }

    @Test
    void individualAndBusinessCustomers() {
        Customer individual = Customer.individual(UUID.randomUUID(), true);
        assertThat(individual.getType()).isEqualTo(CustomerType.INDIVIDUAL);
        assertThat(individual.isOrganizationOwner()).isFalse();

        Customer owner = Customer.businessMember(UUID.randomUUID(), UUID.randomUUID(), OrganizationRole.OWNER, false);
        assertThat(owner.isOrganizationOwner()).isTrue();

        Customer member = Customer.businessMember(UUID.randomUUID(), UUID.randomUUID(), OrganizationRole.MEMBER, false);
        assertThat(member.isOrganizationOwner()).isFalse();
    }
}
