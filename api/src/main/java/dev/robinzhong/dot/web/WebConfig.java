package dev.robinzhong.dot.web;

import dev.robinzhong.dot.api.model.RuleKind;
import org.springframework.context.annotation.Configuration;
import org.springframework.format.FormatterRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
class WebConfig implements WebMvcConfigurer {
    @Override
    public void addFormatters(FormatterRegistry registry) {
        registry.addConverter(String.class, RuleKind.class, RuleKind::fromValue);
    }
}
