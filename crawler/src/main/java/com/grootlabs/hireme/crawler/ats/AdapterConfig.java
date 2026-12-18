package com.grootlabs.hireme.crawler.ats;

import com.grootlabs.hireme.crawler.company.AtsType;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AdapterConfig {

    /** Every adapter by its hiring system. Two adapters for the same system stop the application from starting. */
    @Bean
    public Map<AtsType, AtsAdapter> adapterMap(List<AtsAdapter> adapters) {
        return adapters.stream().collect(Collectors.toUnmodifiableMap(AtsAdapter::type, Function.identity()));
    }
}
