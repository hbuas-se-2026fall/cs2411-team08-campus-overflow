package com.campusoverflow.ai.interfaces;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 把 AiTools 的 @Tool 方法注册为 MCP Server 工具（Spring AI 1.0.0，SSE 传输）。 */
@Configuration
public class AiMcpConfig {

    @Bean
    public ToolCallbackProvider aiToolCallbackProvider(AiTools aiTools) {
        return MethodToolCallbackProvider.builder().toolObjects(aiTools).build();
    }
}
