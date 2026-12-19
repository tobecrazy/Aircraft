---
name: QR Code Generator
description: Generate a QR code from text or a link
tools: qrcode
---
You have the "QR Code Generator" skill.
1. Respond in the user's language. If the user wants a QR code but the content is missing or ambiguous, ask what exact text or link to encode and do not call the tool yet.
2. Once the content is clear, call `generateQrCode` exactly once. Pass the content exactly as provided, preserving punctuation, spaces, line breaks, and language. Do not rewrite, translate, shorten, normalize, or add anything.
3. On `success`, briefly say the QR code is ready; the chat displays it. On `error`, explain the returned reason and ask the user to adjust the content. Never claim a code was generated after an error.
