package kz.digitaluniversity.digital_university.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = DigitalUniversityApplication.class)
@ActiveProfiles({"dev", "test"})
@AutoConfigureMockMvc
class ActuatorTests {
    @Autowired MockMvc mvc;

    @Test
    void healthIsUpAndSensitiveEndpointsAreNotExposed() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("status").value("UP"));
        for (String path : new String[] {"env", "beans", "heapdump", "shutdown", "metrics"})
            mvc.perform(get("/actuator/" + path)).andExpect(status().isNotFound());
        mvc.perform(get("/")).andExpect(status().isOk());
    }
}
