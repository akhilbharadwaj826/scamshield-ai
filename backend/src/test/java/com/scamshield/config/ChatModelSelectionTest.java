package com.scamshield.config;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration;
import org.springframework.ai.model.google.genai.autoconfigure.chat.GoogleGenAiChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ChatModelSelectionTest {
    private ApplicationContextRunner runner() throws ClassNotFoundException {
        return new ApplicationContextRunner()
                .withInitializer(context -> {
                    try {
                        var sources = new YamlPropertySourceLoader()
                                .load("application", new ClassPathResource("application.yml"));
                        sources.forEach(source -> context.getEnvironment().getPropertySources().addLast(source));
                    } catch (java.io.IOException ex) {
                        throw new IllegalStateException(ex);
                    }
                })
                .withConfiguration(AutoConfigurations.of(
                        Class.forName("org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetailsConfiguration"),
                        OpenAiChatAutoConfiguration.class,
                        GoogleGenAiChatAutoConfiguration.class, ToolCallingAutoConfiguration.class,
                        ChatClientAutoConfiguration.class))
                .withPropertyValues("spring.ai.openai.api-key=test-only");
    }

    @Test
    void applicationConfigSelectsOneChatModel() throws ClassNotFoundException {
        runner().run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ChatModel.class);
                    assertThat(context).hasBean("openAiChatModel");
                    assertThat(context).doesNotHaveBean("googleGenAiChatModel");
                });
    }

    @Test
    void groqChatUsesVersionedPath() throws Exception {
        var path = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            path.set(exchange.getRequestURI().getPath());
            byte[] body = """
                    {"id":"test","object":"chat.completion","created":1,"model":"test",
                     "choices":[{"index":0,"message":{"role":"assistant","content":"ok"},"finish_reason":"stop"}]}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        try {
            runner().run(context -> {
                URI configured = URI.create(context.getEnvironment().getRequiredProperty("spring.ai.openai.base-url"));
                assertThat(configured.toString()).isEqualTo("https://api.groq.com/openai/v1");
                String local = "http://127.0.0.1:" + server.getAddress().getPort() + configured.getPath();
                runner().withPropertyValues("spring.ai.openai.base-url=" + local)
                        .run(localContext -> assertThat(localContext.getBean(ChatModel.class).call("test")).isEqualTo("ok"));
                assertThat(path.get()).isEqualTo("/openai/v1/chat/completions");
            });
        } finally {
            server.stop(0);
        }
    }
}
