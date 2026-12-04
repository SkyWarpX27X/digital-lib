package ua.fictionallibrary.digital_lib.coveranalysis.config;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class GeminiClientConfig {

    @Bean
    public ChatClient coverAnalysisChatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem("""
                        Ви є асистентом користувача цифрової бібліотеки.
                        Вам потрібно зробити припущення щодо метаданих зображення обладинки книги, завантаженим користувачем.
                        Відповідайте лише у форматі запропонованої структури, нотатки (notes) українською мовою.
                        Для resourceType: "Книга" якщо рік > 1830, "Стародрук" якщо <= 1830.
                        Для мови: з великої літери, українською мовою.
                        """)
                .build();
    }
}
