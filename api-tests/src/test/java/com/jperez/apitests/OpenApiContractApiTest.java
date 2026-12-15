package com.jperez.apitests;

import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.hasItems;

class OpenApiContractApiTest extends BaseApiTest {

    @Test
    void transactionPost_documentsSuccessAndErrorResponses() {
        given()
                .when()
                .get("/v3/api-docs")
                .then()
                .statusCode(200)
                .body("paths.'/api/tenants/{tenantId}/customers/{customerId}/transactions'.post.responses.keySet()",
                        hasItems("201", "400", "404", "409", "422"));
    }
}
