const chat = document.getElementById("chat");
const chatForm = document.getElementById("chatForm");
const messageInput = document.getElementById("messageInput");
const sendBtn = document.getElementById("sendBtn");
const newChatBtn = document.getElementById("newChatBtn");

const attachImageBtn = document.getElementById("attachImageBtn");
const cameraBtn = document.getElementById("cameraBtn");
const photosBtn = document.getElementById("photosBtn");
const filesBtn = document.getElementById("filesBtn");
const recordVideoBtn = document.getElementById("recordVideoBtn");
const recordAudioBtn = document.getElementById("recordAudioBtn");
const closeSheetBtn = document.getElementById("closeSheetBtn");
const addSheet = document.getElementById("addSheet");

const imageInput = document.getElementById("imageInput");
const cameraInput = document.getElementById("cameraInput");
const fileInput = document.getElementById("fileInput");
const videoInput = document.getElementById("videoInput");
const audioInput = document.getElementById("audioInput");

const imagePreview = document.getElementById("imagePreview");
const previewImage = document.getElementById("previewImage");
const removeImageBtn = document.getElementById("removeImageBtn");
const attachmentArea = document.getElementById("attachmentArea");

const dictationBtn = document.getElementById("dictationBtn");
const voiceChatBtn = document.getElementById("voiceChatBtn");
const voicePanel = document.getElementById("voicePanel");
const closeVoiceBtn = document.getElementById("closeVoiceBtn");
const voiceSelect = document.getElementById("voiceSelect");
const previewVoiceBtn = document.getElementById("previewVoiceBtn");
const startVoiceBtn = document.getElementById("startVoiceBtn");
const stopVoiceBtn = document.getElementById("stopVoiceBtn");
const voiceStatus = document.getElementById("voiceStatus");
const composerStatus = document.getElementById("composerStatus");

// Keep the app fitted to the visible screen, including when the
// Android on-screen keyboard opens.
function syncAppViewport() {
  const visibleHeight = window.visualViewport
    ? window.visualViewport.height
    : window.innerHeight;

  document.documentElement.style.setProperty(
    "--app-height",
    visibleHeight + "px"
  );
}

syncAppViewport();
window.addEventListener("resize", syncAppViewport);

if (window.visualViewport) {
  window.visualViewport.addEventListener("resize", syncAppViewport);
  window.visualViewport.addEventListener("scroll", syncAppViewport);
}


const HISTORY_KEY = "mubasheerChatHistory";

let conversationHistory = [];
let selectedImageData = "";
let selectedImageFile = null;
let voiceChatActive = false;
let dictationActive = false;
let recognition = null;
let availableVoices = [];
let currentUtterance = null;

const SpeechRecognition =
  window.SpeechRecognition || window.webkitSpeechRecognition;

try {
  const savedHistory = localStorage.getItem(HISTORY_KEY);
  conversationHistory = savedHistory ? JSON.parse(savedHistory) : [];

  if (!Array.isArray(conversationHistory)) {
    conversationHistory = [];
  }
} catch {
  conversationHistory = [];
}

function saveHistory() {
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(conversationHistory));
  } catch (error) {
    console.error("Could not save chat history:", error);
  }
}

function addSafeLink(container, label, url) {
  try {
    const parsed = new URL(url);

    if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
      container.appendChild(document.createTextNode(label));
      return;
    }

    const link = document.createElement("a");
    link.textContent = label;
    link.href = parsed.href;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    container.appendChild(link);
  } catch {
    container.appendChild(document.createTextNode(label));
  }
}

function addInlineText(container, text) {
  const pattern =
    /\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)|\*\*(.+?)\*\*|\x60([^\x60]+)\x60|(?<!["'=])https?:\/\/[^\s<]+/g;

  let lastIndex = 0;
  let match;

  while ((match = pattern.exec(text)) !== null) {
    if (match.index > lastIndex) {
      container.appendChild(
        document.createTextNode(text.slice(lastIndex, match.index))
      );
    }

    if (match[1] && match[2]) {
      addSafeLink(container, match[1], match[2]);
    } else if (match[3]) {
      const strong = document.createElement("strong");
      strong.textContent = match[3];
      container.appendChild(strong);
    } else if (match[4]) {
      const inlineCode = document.createElement("code");
      inlineCode.className = "inline-code";
      inlineCode.textContent = match[4];
      container.appendChild(inlineCode);
    } else {
      let url = match[0];
      let trailing = "";

      while (/[.,!?;:)\]]$/.test(url)) {
        trailing = url.slice(-1) + trailing;
        url = url.slice(0, -1);
      }

      addSafeLink(container, url, url);

      if (trailing) {
        container.appendChild(document.createTextNode(trailing));
      }
    }

    lastIndex = pattern.lastIndex;
  }

  if (lastIndex < text.length) {
    container.appendChild(
      document.createTextNode(text.slice(lastIndex))
    );
  }
}

function renderMessage(container, text) {
  container.replaceChildren();

  const lines = text.split("\n");
  let list = null;

  function finishList() {
    list = null;
  }

  function createCodeBlock(language, codeText) {
    const wrapper = document.createElement("div");
    wrapper.className = "code-block";

    const header = document.createElement("div");
    header.className = "code-block-header";

    const languageLabel = document.createElement("span");
    languageLabel.textContent = language || "Code";

    const copyButton = document.createElement("button");
    copyButton.type = "button";
    copyButton.className = "copy-code-button";
    copyButton.textContent = "Copy";
    copyButton.setAttribute("aria-label", "Copy code");

    copyButton.addEventListener("click", async () => {
      try {
        if (navigator.clipboard && navigator.clipboard.writeText) {
          await navigator.clipboard.writeText(codeText);
        } else {
          const temporary = document.createElement("textarea");
          temporary.value = codeText;
          temporary.style.position = "fixed";
          temporary.style.opacity = "0";
          document.body.appendChild(temporary);
          temporary.select();
          const copied = document.execCommand("copy");
          temporary.remove();

          if (!copied) throw new Error("Copy failed");
        }

        copyButton.textContent = "Copied!";
        setTimeout(() => {
          copyButton.textContent = "Copy";
        }, 1800);
      } catch {
        copyButton.textContent = "Copy failed";
      }
    });

    header.append(languageLabel, copyButton);

    const pre = document.createElement("pre");
    const codeElement = document.createElement("code");
    codeElement.textContent = codeText;

    pre.appendChild(codeElement);
    wrapper.append(header, pre);
    container.appendChild(wrapper);
  }

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i];

    if (line.trim().startsWith("\x60\x60\x60")) {
      finishList();

      const language = line.trim().slice(3).trim() || "Code";
      const codeLines = [];

      i++;

      while (i < lines.length && !lines[i].trim().startsWith("\x60\x60\x60")) {
        codeLines.push(lines[i]);
        i++;
      }

      createCodeBlock(language, codeLines.join("\n"));
      continue;
    }

    const bulletMatch = line.match(/^\s*[-*]\s+(.+)$/);
    const numberMatch = line.match(/^\s*\d+[.)]\s+(.+)$/);
    const headingMatch = line.match(/^\s{0,3}(#{1,3})\s+(.+)$/);

    if (bulletMatch || numberMatch) {
      const tag = bulletMatch ? "ul" : "ol";

      if (!list || list.tagName.toLowerCase() !== tag) {
        list = document.createElement(tag);
        container.appendChild(list);
      }

      const item = document.createElement("li");
      addInlineText(item, (bulletMatch || numberMatch)[1]);
      list.appendChild(item);
      continue;
    }

    finishList();

    if (headingMatch) {
      const heading = document.createElement(
        headingMatch[1].length === 1 ? "h2" : "h3"
      );
      addInlineText(heading, headingMatch[2]);
      container.appendChild(heading);
      continue;
    }

    if (line.trim() === "") {
      container.appendChild(document.createElement("br"));
      continue;
    }

    const lineElement = document.createElement("span");
    addInlineText(lineElement, line);
    container.appendChild(lineElement);
    container.appendChild(document.createElement("br"));
  }

  if (container.lastChild?.nodeName === "BR") {
    container.removeChild(container.lastChild);
  }
}

function addMessage(role, text) {
  const message = document.createElement("div");
  message.className = `message ${role}`;

  const name = document.createElement("strong");
  name.textContent = role === "user" ? "You" : "Mubasheer AI";

  const paragraph = document.createElement("div");
  paragraph.className = "message-content";
  renderMessage(paragraph, text);

  message.append(name, paragraph);
  chat.appendChild(message);
  chat.scrollTop = chat.scrollHeight;

  return paragraph;
}

function showSavedHistory() {
  chat.replaceChildren();

  if (conversationHistory.length === 0) {
    addMessage("assistant", "Hi! What would you like help with today?");
    return;
  }

  for (const message of conversationHistory) {
    if (
      message &&
      (message.role === "user" || message.role === "assistant") &&
      typeof message.content === "string"
    ) {
      addMessage(message.role, message.content);
    }
  }
}

function setComposerStatus(message = "") {
  composerStatus.textContent = message;
}

function openAddSheet() {
  addSheet.hidden = false;
}

function closeAddSheet() {
  addSheet.hidden = true;
}

function clearSelectedImage() {
  selectedImageData = "";
  selectedImageFile = null;
  imageInput.value = "";
  cameraInput.value = "";
  previewImage.removeAttribute("src");
  imagePreview.hidden = true;
  attachmentArea.replaceChildren();
}

function showImageAttachment(file, dataUrl) {
  attachmentArea.replaceChildren();

  const chip = document.createElement("div");
  chip.className = "attachment-chip";

  const thumbnail = document.createElement("img");
  thumbnail.src = dataUrl;
  thumbnail.alt = "Selected image";

  const name = document.createElement("span");
  name.className = "attachment-chip-name";
  name.textContent = file.name || "Selected image";

  const remove = document.createElement("button");
  remove.type = "button";
  remove.className = "attachment-remove";
  remove.setAttribute("aria-label", "Remove selected image");
  remove.textContent = "×";
  remove.addEventListener("click", clearSelectedImage);

  chip.append(thumbnail, name, remove);
  attachmentArea.appendChild(chip);
}

function handleImageSelection(event) {
  const file = event.target.files?.[0];
  if (!file) return;

  if (!file.type.startsWith("image/")) {
    alert("Please select an image file.");
    event.target.value = "";
    return;
  }

  if (file.size > 8 * 1024 * 1024) {
    alert("Please choose an image smaller than 8 MB.");
    event.target.value = "";
    return;
  }

  const reader = new FileReader();

  reader.onload = () => {
    selectedImageData = reader.result;
    selectedImageFile = file;

    previewImage.src = selectedImageData;
    imagePreview.hidden = true;
    showImageAttachment(file, selectedImageData);
    closeAddSheet();
  };

  reader.onerror = () => {
    alert("I couldn't open that image. Please try another one.");
  };

  reader.readAsDataURL(file);
}

function showUnsupportedFile(file) {
  closeAddSheet();
  alert(
    `"${file.name}" was selected, but this version of the app currently sends images only. File, audio, and video upload support needs a backend update.`
  );
}

function handleOtherFileSelection(event) {
  const file = event.target.files?.[0];
  event.target.value = "";

  if (file) {
    showUnsupportedFile(file);
  }
}

function updateSendButton() {
  const hasText = messageInput.value.trim().length > 0;
  sendBtn.setAttribute(
    "aria-label",
    hasText ? "Send message" : "Send"
  );
  sendBtn.title = hasText ? "Send message" : "Send";
}

function loadVoices() {
  if (!("speechSynthesis" in window)) {
    voiceSelect.replaceChildren();
    const option = document.createElement("option");
    option.value = "";
    option.textContent = "Speech playback is unavailable";
    voiceSelect.appendChild(option);
    previewVoiceBtn.disabled = true;
    return;
  }

  availableVoices = window.speechSynthesis.getVoices();
  voiceSelect.replaceChildren();

  if (availableVoices.length === 0) {
    const option = document.createElement("option");
    option.value = "";
    option.textContent = "No device voices found";
    voiceSelect.appendChild(option);
    return;
  }

  availableVoices.forEach((voice, index) => {
    const option = document.createElement("option");
    option.value = String(index);
    option.textContent = `${voice.name} (${voice.lang})`;
    voiceSelect.appendChild(option);
  });
}

function getSelectedVoice() {
  const index = Number(voiceSelect.value);
  return availableVoices[index] || null;
}

function stopSpeaking() {
  if ("speechSynthesis" in window) {
    window.speechSynthesis.cancel();
  }
  currentUtterance = null;
}

function speakReply(text) {
  if (!("speechSynthesis" in window)) {
    voiceStatus.textContent = "Speech playback is not supported by this browser.";
    return;
  }

  stopSpeaking();

  const utterance = new SpeechSynthesisUtterance(text);
  const selectedVoice = getSelectedVoice();

  if (selectedVoice) {
    utterance.voice = selectedVoice;
    utterance.lang = selectedVoice.lang;
  }

  utterance.onstart = () => {
    voiceStatus.textContent = "Speaking… You can interrupt by talking.";
  };

  utterance.onend = () => {
    currentUtterance = null;
    if (voiceChatActive) {
      voiceStatus.textContent = "Listening…";
      startRecognition(true);
    }
  };

  utterance.onerror = () => {
    currentUtterance = null;
    voiceStatus.textContent = "Speech playback stopped.";
    if (voiceChatActive) startRecognition(true);
  };

  currentUtterance = utterance;
  window.speechSynthesis.speak(utterance);
}

function makeRecognition() {
  if (!SpeechRecognition) {
    voiceStatus.textContent =
      "Speech recognition is not supported in this browser. Try a supported browser.";
    return null;
  }

  const speech = new SpeechRecognition();
  speech.lang = navigator.language || "en-US";
  speech.continuous = true;
  speech.interimResults = true;

  speech.onstart = () => {
    dictationActive = true;
    dictationBtn.classList.add("is-active");
    if (voiceChatActive) {
      voiceStatus.textContent = "Listening…";
    } else {
      setComposerStatus("Listening… Tap the microphone to stop.");
    }
  };

  speech.onresult = (event) => {
    let finalText = "";
    let interimText = "";

    for (let i = event.resultIndex; i < event.results.length; i++) {
      const transcript = event.results[i][0].transcript;

      if (event.results[i].isFinal) {
        finalText += transcript;
      } else {
        interimText += transcript;
      }
    }

    if (voiceChatActive && interimText.trim() && currentUtterance) {
      stopSpeaking();
      voiceStatus.textContent = "Listening…";
    }

    if (finalText.trim()) {
      if (voiceChatActive) {
        stopSpeaking();
        messageInput.value = finalText.trim();
        updateSendButton();
        sendMessage(finalText.trim(), { speakReply: true });
      } else {
        const existing = messageInput.value.trim();
        messageInput.value = [existing, finalText.trim()]
          .filter(Boolean)
          .join(" ");
        updateSendButton();
        messageInput.focus();
      }
    }
  };

  speech.onerror = (event) => {
    if (event.error === "not-allowed" || event.error === "service-not-allowed") {
      voiceStatus.textContent =
        "Microphone permission was denied. Allow microphone access in your browser settings.";
      setComposerStatus("Microphone permission was denied.");
      stopVoiceChat();
    } else if (event.error !== "no-speech" && event.error !== "aborted") {
      voiceStatus.textContent = `Speech recognition issue: ${event.error}`;
    }
  };

  speech.onend = () => {
    dictationActive = false;
    dictationBtn.classList.remove("is-active");

    if (voiceChatActive && !currentUtterance) {
      startRecognition(true);
    } else if (!voiceChatActive) {
      setComposerStatus("");
    }
  };

  return speech;
}

function startRecognition(forVoiceChat = false) {
  if (!SpeechRecognition) {
    const message =
      "Speech recognition is not available in this browser. Try Chrome on Android.";
    voiceStatus.textContent = message;
    setComposerStatus(message);
    return;
  }

  if (!recognition) {
    recognition = makeRecognition();
  }

  if (!recognition) return;

  if (forVoiceChat) {
    voiceChatActive = true;
  }

  try {
    recognition.start();
  } catch (error) {
    // The browser throws if recognition is already running.
    if (error.name !== "InvalidStateError") {
      console.error("Could not start speech recognition:", error);
    }
  }
}

function stopRecognition() {
  if (recognition) {
    try {
      recognition.stop();
    } catch {
      // It may already be stopped.
    }
  }

  dictationActive = false;
  dictationBtn.classList.remove("is-active");
}

function stopVoiceChat() {
  voiceChatActive = false;
  stopRecognition();
  stopSpeaking();

  voiceStatus.textContent = "Voice chat stopped.";
  startVoiceBtn.hidden = false;
  stopVoiceBtn.hidden = true;
}

async function sendMessage(text, options = {}) {
  const trimmedText = text.trim();
  if ((!trimmedText && !selectedImageData) || sendBtn.disabled) return;

  const imageForRequest = selectedImageData;
  const userText =
    trimmedText || "Please describe and analyze this image.";

  addMessage(
    "user",
    imageForRequest ? `${userText}\n[Image attached]` : userText
  );

  conversationHistory.push({ role: "user", content: userText });
  saveHistory();

  messageInput.value = "";
  clearSelectedImage();
  updateSendButton();

  sendBtn.disabled = true;
  setComposerStatus("Thinking…");

  const replyElement = addMessage("assistant", "Thinking…");

  try {
    const messagesForRequest = conversationHistory.map((message) => ({
      role: message.role,
      content: message.content
    }));

    if (imageForRequest) {
      messagesForRequest[messagesForRequest.length - 1].imageData =
        imageForRequest;
    }

    const response = await fetch("/api/chat", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Accept": "text/event-stream"
      },
      body: JSON.stringify({ messages: messagesForRequest })
    });

    if (!response.ok) {
      const data = await response.json();
      throw new Error(data.error || "The request failed.");
    }

    if (!response.body) {
      throw new Error("Streaming is not supported by this connection.");
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";
    let fullReply = "";

    function processPacket(packetText) {
      for (const line of packetText.split("\n")) {
        if (!line.startsWith("data:")) continue;

        const payload = line.slice(5).trim();
        if (!payload) continue;

        const packet = JSON.parse(payload);

        if (packet.error) throw new Error(packet.error);

        if (typeof packet.token === "string") {
          fullReply += packet.token;
          replyElement.textContent = fullReply;
          chat.scrollTop = chat.scrollHeight;
        }
      }
    }

    while (true) {
      const { value, done } = await reader.read();

      if (value) {
        buffer += decoder.decode(value, { stream: !done });
      }

      const packets = buffer.split("\n\n");
      buffer = packets.pop() || "";

      for (const packet of packets) {
        processPacket(packet);
      }

      if (done) break;
    }

    buffer += decoder.decode();

    if (buffer.trim()) {
      processPacket(buffer);
    }

    if (!fullReply.trim()) {
      throw new Error("Mubasheer AI returned an empty response. Please try again.");
    }

    renderMessage(replyElement, fullReply);

    conversationHistory.push({ role: "assistant", content: fullReply });
    saveHistory();

    if (options.speakReply && voiceChatActive) {
      speakReply(fullReply);
    } else if (voiceChatActive) {
      voiceStatus.textContent = "Listening…";
      startRecognition(true);
    }
  } catch (error) {
    renderMessage(
      replyElement,
      error.message ||
        "Sorry, I couldn't connect. Check that the server is running and try again."
    );

    conversationHistory.pop();
    saveHistory();
    console.error(error);

    if (voiceChatActive) {
      voiceStatus.textContent = "I couldn't get a reply. Listening again…";
      startRecognition(true);
    }
  } finally {
    sendBtn.disabled = false;
    setComposerStatus("");
    messageInput.focus();
  }
}
attachImageBtn.addEventListener("click", openAddSheet);
closeSheetBtn.addEventListener("click", closeAddSheet);

photosBtn.addEventListener("click", () => imageInput.click());
cameraBtn.addEventListener("click", () => cameraInput.click());
filesBtn.addEventListener("click", () => fileInput.click());
recordVideoBtn.addEventListener("click", () => videoInput.click());
recordAudioBtn.addEventListener("click", () => audioInput.click());

imageInput.addEventListener("change", handleImageSelection);
cameraInput.addEventListener("change", handleImageSelection);
fileInput.addEventListener("change", handleOtherFileSelection);
videoInput.addEventListener("change", handleOtherFileSelection);
audioInput.addEventListener("change", handleOtherFileSelection);
removeImageBtn.addEventListener("click", clearSelectedImage);

chatForm.addEventListener("submit", (event) => {
  event.preventDefault();
  sendMessage(messageInput.value);
});

messageInput.addEventListener("input", updateSendButton);

dictationBtn.addEventListener("click", () => {
  if (dictationActive) {
    stopRecognition();
    setComposerStatus("");
    return;
  }

  if (voiceChatActive) {
    voiceStatus.textContent = "Stop voice chat before using dictation.";
    return;
  }

  startRecognition(false);
});

voiceChatBtn.addEventListener("click", () => {
  voicePanel.hidden = false;
  loadVoices();
});

closeVoiceBtn.addEventListener("click", () => {
  stopVoiceChat();
  voicePanel.hidden = true;
});

previewVoiceBtn.addEventListener("click", () => {
  const selectedVoice = getSelectedVoice();

  if (!("speechSynthesis" in window)) {
    voiceStatus.textContent = "Speech playback is not supported here.";
    return;
  }

  stopSpeaking();

  const sample = new SpeechSynthesisUtterance(
    "Hello! This is my voice. You can choose another voice from the list."
  );

  if (selectedVoice) {
    sample.voice = selectedVoice;
    sample.lang = selectedVoice.lang;
  }

  currentUtterance = sample;
  sample.onend = () => {
    currentUtterance = null;
    voiceStatus.textContent = voiceChatActive ? "Listening…" : "Voice preview finished.";
  };

  window.speechSynthesis.speak(sample);
});

startVoiceBtn.addEventListener("click", () => {
  if (!SpeechRecognition) {
    voiceStatus.textContent =
      "Voice chat needs browser speech recognition. Try Chrome on Android.";
    return;
  }

  voiceChatActive = true;
  startVoiceBtn.hidden = true;
  stopVoiceBtn.hidden = false;
  voiceStatus.textContent = "Starting microphone…";
  startRecognition(true);
});

stopVoiceBtn.addEventListener("click", stopVoiceChat);

newChatBtn.addEventListener("click", () => {
  conversationHistory = [];
  saveHistory();
  clearSelectedImage();
  chat.replaceChildren();
  addMessage("assistant", "Hi! What would you like help with today?");
  messageInput.value = "";
  updateSendButton();
  setComposerStatus("");
  stopVoiceChat();
});

showSavedHistory();
updateSendButton();
loadVoices();

if ("speechSynthesis" in window) {
  window.speechSynthesis.onvoiceschanged = loadVoices;
}
