package com.neu.CoursePlatform.student.tower;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static com.neu.CoursePlatform.student.tower.DrillEligibility.Award.*;

class DrillEligibilityTest {
    @Test void sharedReceipts() throws Exception {
        var fixture = new ObjectMapper().readTree(Path.of("../docs/02-需求与规划/T6-2三人分工/联调样例与预期结果.json").toFile());
        var start = OffsetDateTime.parse(fixture.get("at").textValue());
        var policy = new DrillEligibility("7701","1","R7","N4","102",start);
        var now = start.plusMinutes(7);
        for (var test : fixture.get("receiptTests")) {
            var award = policy.evaluate(test.get("receipt"),now,test.path("consumed").asBoolean());
            assertThat(award).as(test.get("name").textValue()).isEqualTo(test.get("eligible").asBoolean() ? SMALL_POTION : NONE);
        }
        ObjectNode receipt = fixture.at("/base/receipt").deepCopy();
        assertThat(policy.evaluate(receipt,start,false)).isEqualTo(NONE);
        assertThat(policy.evaluate(receipt.put("correctCount",3),now,false)).isEqualTo(SKIP_ELITE);
        assertThat(policy.evaluate(receipt.put("finishedAt",start.toString()),now,false)).isEqualTo(NONE);
    }
}
