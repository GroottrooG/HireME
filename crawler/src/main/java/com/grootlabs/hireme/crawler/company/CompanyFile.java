package com.grootlabs.hireme.crawler.company;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.bind.BindHandler;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** Reads {@code data/companies.yaml}. Fails on a misspelled field, a bad value or a repeated domain. */
@Component
class CompanyFile {

    List<Company> read(Resource file) throws IOException {
        var sources = new MutablePropertySources();
        new YamlPropertySourceLoader().load("companies", file).forEach(sources::addLast);
        List<Company> companies = new Binder(ConfigurationPropertySources.from(sources))
                .bind(
                        "companies",
                        Bindable.listOf(Company.class),
                        new NoUnboundElementsBindHandler(BindHandler.DEFAULT))
                .get();

        Set<String> domains = new HashSet<>();
        for (Company company : companies) {
            if (!domains.add(company.domain())) {
                throw new IllegalArgumentException(company.domain() + " is listed twice");
            }
        }
        return companies;
    }
}
