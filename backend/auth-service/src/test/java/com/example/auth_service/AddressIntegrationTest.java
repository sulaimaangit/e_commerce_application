package com.example.auth_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.auth_service.entity.UserAddress;
import com.example.auth_service.repository.UserAddressRepo;
import com.example.auth_service.support.AuthIntegrationBase;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AddressIntegrationTest extends AuthIntegrationBase {
    @Autowired UserAddressRepo addresses;

    private static String address(String label, String extra) {
        return """
                {"label":"%s","recipientName":"Asha Rao","phone":"98765 43210","line1":"12 MG Road","line2":"Indiranagar",
                 "landmark":"Near the metro","city":"Bengaluru","state":"karnataka","pincode":"560038"%s}""".formatted(label, extra);
    }

    private JsonNode add(Session who, String label, boolean makeDefault) throws Exception {
        return body(POST("/api/users/me/addresses", who, address(label, makeDefault ? ",\"isDefault\":true" : "")).andExpect(status().isCreated()));
    }

    private long defaultCount(Session who) {
        return addresses.findByUserIdOrderByDefaultAddressDescCreatedAtDescIdDesc(who.userId()).stream()
                .filter(UserAddress::isDefaultAddress).count();
    }

    @Test
    void theFirstAddressBecomesTheDefaultAndValuesAreNormalised() throws Exception {
        Session me = newCustomer();
        GET("/api/users/me/addresses", me).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        POST("/api/users/me/addresses", me, address("Home", "")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andExpect(jsonPath("$.state").value("Karnataka"))       // canonical spelling from the fixed list
                .andExpect(jsonPath("$.phone").value("+919876543210"))
                .andExpect(jsonPath("$.pincode").value("560038"))
                .andExpect(jsonPath("$.landmark").value("Near the metro"));
        JsonNode second = add(me, "Office", false);
        assertThat(second.get("isDefault").asBoolean()).isFalse();
        assertThat(defaultCount(me)).isEqualTo(1);
    }

    @Test
    void settingADefaultMovesItAndThereIsAlwaysExactlyOne() throws Exception {
        Session me = newCustomer();
        long home = add(me, "Home", false).get("id").asLong();
        long office = add(me, "Office", false).get("id").asLong();
        long cabin = add(me, "Cabin", true).get("id").asLong(); // created as the new default
        assertThat(defaultCount(me)).isEqualTo(1);
        GET("/api/users/me/addresses", me).andExpect(jsonPath("$[0].id").value(cabin)).andExpect(jsonPath("$[0].isDefault").value(true));

        POST("/api/users/me/addresses/" + home + "/default", me, null).andExpect(status().isOk()).andExpect(jsonPath("$.isDefault").value(true));
        assertThat(defaultCount(me)).isEqualTo(1);
        POST("/api/users/me/addresses/" + home + "/default", me, null).andExpect(status().isOk()); // already default: harmless
        PUT("/api/users/me/addresses/" + office, me, address("Office 2", ",\"isDefault\":true")).andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true)).andExpect(jsonPath("$.label").value("Office 2"));
        assertThat(defaultCount(me)).isEqualTo(1);
        // a PUT cannot leave the user with no default
        PUT("/api/users/me/addresses/" + office, me, address("Office 3", ",\"isDefault\":false")).andExpect(jsonPath("$.isDefault").value(true));
        assertThat(defaultCount(me)).isEqualTo(1);
        GET("/api/users/me/addresses", me).andExpect(jsonPath("$[0].id").value(office));
    }

    @Test
    void deletingTheDefaultPromotesTheMostRecentAddress() throws Exception {
        Session me = newCustomer();
        long first = add(me, "First", false).get("id").asLong();   // default (first one)
        long second = add(me, "Second", false).get("id").asLong();
        long third = add(me, "Third", false).get("id").asLong();   // most recent
        DELETE("/api/users/me/addresses/" + first, me, null).andExpect(status().isNoContent());
        GET("/api/users/me/addresses", me).andExpect(jsonPath("$[0].id").value(third)).andExpect(jsonPath("$[0].isDefault").value(true))
                .andExpect(jsonPath("$[1].id").value(second)).andExpect(jsonPath("$[1].isDefault").value(false));
        // deleting a non-default leaves the default alone; deleting the last one leaves none (and no error)
        DELETE("/api/users/me/addresses/" + second, me, null).andExpect(status().isNoContent());
        assertThat(defaultCount(me)).isEqualTo(1);
        DELETE("/api/users/me/addresses/" + third, me, null).andExpect(status().isNoContent());
        GET("/api/users/me/addresses", me).andExpect(jsonPath("$").isEmpty());
        // and the next one added becomes the default again
        assertThat(add(me, "Fresh", false).get("isDefault").asBoolean()).isTrue();
    }

    @Test
    void anAccountCanSaveAtMostTenAddresses() throws Exception {
        Session me = newCustomer();
        for (int i = 1; i <= 10; i++) add(me, "Address " + i, false);
        POST("/api/users/me/addresses", me, address("Eleventh", "")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("10 addresses")));
        assertThat(addresses.countByUserId(me.userId())).isEqualTo(10);
        // freeing a slot allows another
        long any = body(GET("/api/users/me/addresses", me)).get(9).get("id").asLong();
        DELETE("/api/users/me/addresses/" + any, me, null).andExpect(status().isNoContent());
        POST("/api/users/me/addresses", me, address("Eleventh", "")).andExpect(status().isCreated());
    }

    @Test
    void theLimitHoldsEvenWhenManyAddressesAreSavedAtTheSameMoment() throws Exception {
        Session me = newCustomer();
        var pool = Executors.newFixedThreadPool(8);
        var go = new CountDownLatch(1);
        List<Callable<Integer>> attempts = IntStream.range(0, 14).<Callable<Integer>>mapToObj(i -> () -> {
            go.await();
            return POST("/api/users/me/addresses", me, address("Race " + i, "")).andReturn().getResponse().getStatus();
        }).toList();
        var futures = attempts.stream().map(pool::submit).toList();
        go.countDown();
        int created = 0;
        for (var future : futures) if (future.get() == 201) created++;
        pool.shutdown();
        assertThat(created).isEqualTo(10);
        assertThat(addresses.countByUserId(me.userId())).isEqualTo(10);
        assertThat(defaultCount(me)).isEqualTo(1);
    }

    @Test
    void invalidAddressesReportEveryProblemAsAFieldError() throws Exception {
        Session me = newCustomer();
        var body = body(POST("/api/users/me/addresses", me, """
                {"label":"Home","recipientName":"A","phone":"12345","line1":"12 MG Road","city":"Bengaluru",
                 "state":"Atlantis","pincode":"012345"}""").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED")));
        assertThat(body.get("fieldErrors").toString()).contains("recipientName", "phone", "state", "pincode");
        for (String pin : new String[] {"012345", "56003", "5600388", "abcdef", "56 0038"}) {
            POST("/api/users/me/addresses", me, address("Home", "").replace("560038", pin)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("pincode"));
        }
        for (String state : new String[] {"", "Bangalore", "KA", "India"}) {
            POST("/api/users/me/addresses", me, address("Home", "").replace("karnataka", state)).andExpect(status().isBadRequest());
        }
        POST("/api/users/me/addresses", me, address("  ", "")).andExpect(status().isBadRequest());
        POST("/api/users/me/addresses", me, address("Home", "").replace("98765 43210", "0221234567")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));
        POST("/api/users/me/addresses", me, address("Home", "").replace("Bengaluru", "")).andExpect(status().isBadRequest());
        POST("/api/users/me/addresses", me, "{}").andExpect(status().isBadRequest());
        assertThat(addresses.countByUserId(me.userId())).isZero();
        // every state and union territory on the shared list is accepted
        for (JsonNode state : body(GET("/api/users/states", me))) {
            POST("/api/users/me/addresses", me, address("Home", "").replace("karnataka", state.asText())).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.state").value(state.asText()));
            addresses.deleteAll(addresses.findByUserIdOrderByDefaultAddressDescCreatedAtDescIdDesc(me.userId()));
        }
    }

    @Test
    void someoneElsesAddressLooksLikeItDoesNotExist() throws Exception {
        Session alice = newCustomer();
        Session bob = newCustomer();
        long aliceHome = add(alice, "Home", false).get("id").asLong();
        add(bob, "Home", false);
        PUT("/api/users/me/addresses/" + aliceHome, bob, address("Stolen", "")).andExpect(status().isNotFound());
        DELETE("/api/users/me/addresses/" + aliceHome, bob, null).andExpect(status().isNotFound());
        POST("/api/users/me/addresses/" + aliceHome + "/default", bob, null).andExpect(status().isNotFound());
        PUT("/api/users/me/addresses/999999999", bob, address("Nope", "")).andExpect(status().isNotFound());
        GET("/api/users/me/addresses", bob).andExpect(jsonPath("$[*].label", contains("Home")));
        assertThat(addresses.findById(aliceHome).orElseThrow().getLabel()).isEqualTo("Home");
        // and the lists never mix
        GET("/api/users/me/addresses", alice).andExpect(jsonPath("$[0].id").value(aliceHome));
        GET("/api/users/me/addresses", null).andExpect(status().isUnauthorized());
    }
}
