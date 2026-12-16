package com.jperez.apitests;

import org.junit.jupiter.api.Test;

import static com.jperez.apitests.support.ApiFixtures.*;
import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;

class MalformedRequestApiTest extends BaseApiTest {

    @Test
    void unknownTransactionType_returns400() {
        String tenantId = createTenant("Malformed Store");
        String customerId = createCustomer(tenantId, "Jane", "Doe");
        String employeeId = createEmployee(tenantId, "John", "Smith");

        String body = String.format("""
                {
                    "employeeId": "%s",
                    "type": "REFUND",
                    "amount": 10.00,
                    "reason": "Bad type"
                }
                """, employeeId);

        given()
                .contentType("application/json")
                .body(body)
                .when()
                .post("/api/tenants/{tenantId}/customers/{customerId}/transactions", tenantId, customerId)
                .then()
                .statusCode(400)
                .body("error", equalTo("Bad Request"));
    }

    @Test
    void nonUuidCustomerId_returns400() {
        String tenantId = createTenant("Malformed Store");

        given()
                .when()
                .get("/api/tenants/{tenantId}/customers/{customerId}", tenantId, "abc")
                .then()
                .statusCode(400)
                .body("error", equalTo("Bad Request"));
    }

    @Test
    void unsupportedMethod_returns405() {
        String tenantId = createTenant("Method Store");
        String customerId = createCustomer(tenantId, "Jane", "Doe");

        given()
                .when()
                .delete("/api/tenants/{tenantId}/customers/{customerId}/transactions", tenantId, customerId)
                .then()
                .statusCode(405)
                .header("Allow", containsString("POST"));
    }

    @Test
    void unsupportedContentType_returns415() {
        String tenantId = createTenant("Media Store");
        String customerId = createCustomer(tenantId, "Jane", "Doe");

        given()
                .contentType("text/plain")
                .body("not json")
                .when()
                .post("/api/tenants/{tenantId}/customers/{customerId}/transactions", tenantId, customerId)
                .then()
                .statusCode(415);
    }

    @Test
    void unknownPath_returns404() {
        given()
                .when()
                .get("/api/does-not-exist")
                .then()
                .statusCode(404);
    }
}
