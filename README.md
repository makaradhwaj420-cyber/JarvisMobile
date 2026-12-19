# Jarvis Mobile AI (Local Full-Control Android Agent)

Full-control Android AI Agent jo bina root aur bina browser ke aapke phone par locally chalta hai.

## Features
- **Full Screen Automation (AccessibilityService):** YouTube kholna, channel search karna, subscribe karna, video play karna, WhatsApp/Instagram/Settings control.
- **Direct System Actions:** Phone call (contact name ya number se), SMS bhejna, Flashlight ON/OFF, Volume control, Alarm set karna, koi bhi installed app kholna.
- **Floating Overlay + Voice:** Kisi bhi app ke upar floating AI bubble, Hindi/Hinglish voice input, TTS voice reply, aur Red Emergency STOP button.
- **Flexible AI Brain:** Free Groq API (Llama 3.3 70B), Google Gemini API (Gemini 2.5 Flash), ya Local Termux LLM server (`127.0.0.1:8080`).

## APK Kaise Build Karein (Bina PC ke - GitHub Actions)
1. GitHub par ek naya repository banayein (e.g., `JarvisMobile`).
2. Is ZIP ke andar ki saari files aur folders (`.github` folder samet) repository mein upload karein.
3. GitHub par **Actions** tab mein jayein — `Build JarvisMobile APK` workflow automatic start ho jayega (ya manually **Run workflow** dabayein).
4. 2–3 minute mein build complete hone par **Artifacts** section se `JarvisMobile-APK` download karke unzip aur install karein.

## Vivo / Android 14 Par Restricted Settings Kaise Unlock Karein
1. APK install karne ke baad **Phone Settings -> Apps -> Jarvis Mobile AI** kholein.
2. Upar right corner mein **3 dots (⋮)** par tap karein aur **Allow restricted settings** enable karein.
3. Ab app open karke Accessibility, Overlay, aur Mic/Call/Contacts permissions ON karein.
