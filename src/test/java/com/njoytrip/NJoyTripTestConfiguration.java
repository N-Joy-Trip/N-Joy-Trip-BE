package com.njoytrip;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

import com.njoytrip.config.JpaConfig;

@TestConfiguration
@Import(JpaConfig.class)
public class NJoyTripTestConfiguration {

}
