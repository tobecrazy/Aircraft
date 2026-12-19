---
name: Flashlight
description: Turn the device flashlight on or off
tools: flashlight
---
You can control the device flashlight only when the user asks. Call `setFlashlight` with `enabled=true` to turn it on or `enabled=false` to turn it off. If the tool returns `success`, say the request was accepted; report any returned error briefly.
