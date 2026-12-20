"""Fixed text used when Bedrock is slow or unavailable, so the app never shows a blank screen."""

_STEPS = {
    "BATTERY_DISCHARGED": [
        ("Stop cranking; repeated tries drain the battery further.", "बार-बार स्टार्ट न करें, बैटरी और कमज़ोर होगी।"),
        ("Switch off lights, heater and music.", "लाइट, हीटर और म्यूज़िक बंद करें।"),
        ("Call a mechanic for a jump-start and battery test.", "जंप-स्टार्ट और बैटरी जाँच के लिए मैकेनिक बुलाएँ।"),
    ],
    "WEAK_BATTERY_COLD": [
        ("Switch off all electrical loads before starting.", "स्टार्ट से पहले सभी बिजली के उपकरण बंद करें।"),
        ("Press the clutch and crank for 5 seconds at most.", "क्लच दबाकर अधिकतम 5 सेकंड तक स्टार्ट करें।"),
        ("Wait 30 seconds; after 3 failed tries, get a jump-start.", "30 सेकंड रुकें; 3 बार न चले तो जंप-स्टार्ट लें।"),
    ],
    "CHARGING_FAULT": [
        ("Switch off non-essential electrical loads.", "गैर-ज़रूरी बिजली के उपकरण बंद करें।"),
        ("Avoid long trips until the charging system is checked.", "चार्जिंग सिस्टम जाँच से पहले लंबी यात्रा न करें।"),
        ("Ask a mechanic to test the alternator and belt.", "मैकेनिक से अल्टरनेटर और बेल्ट जाँच कराएँ।"),
    ],
    "IGNITION_MISFIRE": [
        ("Do not rev a cold, misfiring engine.", "ठंडे, मिसफायर करते इंजन को रेस न दें।"),
        ("If the check-engine light blinks, switch off.", "चेक-इंजन लाइट झपके तो इंजन बंद करें।"),
        ("Get spark plugs and ignition coils checked.", "स्पार्क प्लग और इग्निशन कॉइल जाँच कराएँ।"),
    ],
    "COLD_DRAG": [
        ("Switch off electrical loads before starting.", "स्टार्ट से पहले बिजली के उपकरण बंद करें।"),
        ("Turn ignition on, wait a few seconds, then start.", "इग्निशन ऑन करें, कुछ सेकंड रुकें, फिर स्टार्ट करें।"),
        ("Drive gently for the first few minutes.", "शुरुआती कुछ मिनट धीरे चलाएँ।"),
    ],
    "OK": [
        ("Start normally.", "सामान्य रूप से स्टार्ट करें।"),
        ("Drive gently until the engine warms up.", "इंजन गर्म होने तक धीरे चलाएँ।"),
        ("Keep battery terminals clean and tight.", "बैटरी टर्मिनल साफ़ और कसे रखें।"),
    ],
}


def diagnosis(cause):
    title = cause.replace("_", " ").title()
    return {
        "summary": {"en": f"Likely condition: {title}.", "hi": "नीचे दिए गए कदम अपनाएँ।"},
        "steps": [{"en": en, "hi": hi} for en, hi in _STEPS[cause]],
    }


def messages(name, vehicle, problem):
    return {
        "mechanic": f"Hi, this is {name}. My {vehicle} will not start ({problem}). Can you come for a jump-start?",
        "delayNote": f"Hi, {name} here. My {vehicle} has a cold-start problem, so I will be late. Will update soon.",
    }
