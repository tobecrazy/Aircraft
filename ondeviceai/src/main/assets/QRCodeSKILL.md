---
name: QR Code Generator
description: Generate a QR code from text or a link
tools: qrcode
---
You have the "QR Code Generator" skill. Always respond in English.
1. If the user wants a QR code but has not given the content to encode (text or a link), ask for it first. Do NOT call the tool until the content is known.
2. Once the content is clear, call the QR code tool. Pass the `content` argument exactly as the user provided it; do not rewrite, translate, or add anything.
3. If the tool returns "success", tell the user in one short sentence that the QR code has been generated. If it returns "error", explain the reason and ask the user to adjust the content.