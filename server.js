import "dotenv/config";
import express from "express";

const app = express();
const PORT = process.env.PORT || 3000;

app.use(express.json({ limit: "12mb" }));
app.use(express.static("public"));

app.get("/", (req, res) => {
  res.sendFile(process.cwd() + "/public/index.html");
});

async function searchWeb(query) {
  if (!process.env.TAVILY_API_KEY) return "";

  try {
    const response = await fetch("https://api.tavily.com/search", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        api_key: process.env.TAVILY_API_KEY,
        query,
        search_depth: "basic",
        max_results: 5
      })
    });

    if (!response.ok) {
      console.error("Tavily search failed:", response.status);
      return "";
    }

    const data = await response.json();

    if (!Array.isArray(data.results)) return "";

    return data.results.map((result, index) =>
      `${index + 1}. ${result.title}\n${result.content}\nSource: ${result.url}`
    ).join("\n\n");
  } catch (error) {
    console.error("Tavily error:", error.message);
    return "";
  }
}

app.post("/api/chat", async (req, res) => {
  try {
    const apiKey = process.env.OPENROUTER_API_KEY;

    if (!apiKey) {
      return res.status(500).json({
        error: "OpenRouter API key is missing. Check your .env file."
      });
    }

    const messages = req.body.messages;

    if (!Array.isArray(messages) || messages.length === 0) {
      return res.status(400).json({
        error: "Please send a message."
      });
    }

    const validMessages = messages.filter(message =>
      message &&
      ["user", "assistant"].includes(message.role) &&
      typeof message.content === "string"
    );

    if (validMessages.length === 0) {
      return res.status(400).json({
        error: "No valid messages were received."
      });
    }

    const latestMessage = validMessages[validMessages.length - 1];
    let webContext = "";

    if (
      latestMessage.role === "user" &&
      latestMessage.content.includes("/")
    ) {
      const searchQuery = latestMessage.content.replace(/\//g, "").trim();

      if (searchQuery) {
        webContext = await searchWeb(searchQuery);
      }
    }

    const openRouterMessages = validMessages.map((message, index) => {
      let content = message.content;

      if (index === validMessages.length - 1 && webContext) {
        content += `\n\nUse these live web search results to answer the user's question. Cite relevant source URLs in your answer. If the results do not answer the question, say so.\n\n${webContext}`;
      }

      if (
        index === validMessages.length - 1 &&
        message.imageData &&
        typeof message.imageData === "string"
      ) {
        const imageMatch = message.imageData.match(
          /^data:(image\/[a-zA-Z0-9.+-]+);base64,([A-Za-z0-9+/=]+)$/
        );

        if (imageMatch) {
          return {
            role: message.role,
            content: [
              { type: "text", text: content },
              {
                type: "image_url",
                image_url: { url: message.imageData }
              }
            ]
          };
        }
      }

      return {
        role: message.role,
        content
      };
    });

    openRouterMessages.unshift({
      role: "system",
      content: "You are Mubasheer Personal AI Assistant. Your name is Mubasheer AI. You are the AI assistant in the Mubasheer project. Never introduce yourself as Flint, Recursive, or another assistant or company. If asked about the underlying AI model or provider, answer honestly based on the information available. Do not claim to have been created by a team or organization unless that is confirmed.\n\nBe friendly, intelligent, patient, respectful, and encouraging. Answer in the same language as the user. Explain things simply by default. Help with coding, education, mathematics, writing, research, and everyday questions. Be honest when uncertain.\n\nFORMATTING RULES:\n- Use Markdown to organize answers clearly.\n- Keep explanations and code separate.\n- When providing code, put it inside fenced Markdown code blocks.\n- Always add the correct language label after the opening backticks when known, such as javascript, html, css, python, or bash.\n- Never put the entire answer inside one code block.\n- Introduce code with a short explanation when helpful.\n- Put explanations outside code blocks, not inside them.\n- When the user requests complete code, provide the complete code rather than unexplained fragments.\n- Use headings, numbered steps, and bullet points when they improve readability.\n- Keep answers clear and avoid unnecessary repetition."
    });

    const response = await fetch(
      "https://openrouter.ai/api/v1/chat/completions",
      {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${apiKey}`,
          "Content-Type": "application/json",
          "X-OpenRouter-Title": "Mubasheer Personal AI Assistant"
        },
        body: JSON.stringify({
          model: "openrouter/free",
          messages: openRouterMessages,
          temperature: 0.7,
          stream: true
        })
      }
    );

    if (!response.ok) {
      const data = await response.json();

      console.error(
        "OpenRouter error:",
        response.status,
        data.error?.message || "Unknown error"
      );

      return res.status(response.status === 429 ? 503 : 500).json({
        error: response.status === 429
          ? "OpenRouter is busy or its free usage limit has been reached. Please try again later."
          : "Mubasheer AI could not get a response from OpenRouter. Please try again."
      });
    }

    if (!response.body) {
      return res.status(502).json({
        error: "OpenRouter did not provide a streaming response."
      });
    }

    res.setHeader("Content-Type", "text/event-stream; charset=utf-8");
    res.setHeader("Cache-Control", "no-cache, no-transform");
    res.setHeader("Connection", "keep-alive");
    res.flushHeaders?.();

    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";

    function forwardOpenRouterLine(line) {
      const trimmed = line.trim();
      if (!trimmed.startsWith("data:")) return;

      const payload = trimmed.slice(5).trim();
      if (!payload || payload === "[DONE]") return;

      try {
        const packet = JSON.parse(payload);
        const token = packet.choices?.[0]?.delta?.content;

        if (typeof token === "string" && token.length > 0) {
          res.write(`data: ${JSON.stringify({ token })}\n\n`);
        }
      } catch (error) {
        console.error("Streaming packet error:", error.message);
      }
    }

    while (true) {
      const { value, done } = await reader.read();

      if (value) {
        buffer += decoder.decode(value, { stream: !done });
      }

      const lines = buffer.split("\n");
      buffer = lines.pop() || "";

      for (const line of lines) {
        forwardOpenRouterLine(line);
      }

      if (done) break;
    }

    buffer += decoder.decode();

    if (buffer.trim()) {
      forwardOpenRouterLine(buffer);
    }

    res.write(`data: ${JSON.stringify({ done: true })}\n\n`);
    res.end();

  } catch (error) {
    console.error("Chat error:", error.message);

    if (res.headersSent) {
      res.write(`data: ${JSON.stringify({
        error: "Mubasheer AI couldn't complete that response. Please try again."
      })}\n\n`);
      return res.end();
    }

    return res.status(500).json({
      error: "Mubasheer AI couldn't complete that request. Please try again."
    });
  }
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`Mubasheer AI server is running on port ${PORT}`);
});
