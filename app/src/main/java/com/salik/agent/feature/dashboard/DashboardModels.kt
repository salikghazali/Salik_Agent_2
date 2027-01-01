package com.salik.agent.feature.dashboard

import com.salik.agent.data.model.AppLanguage

enum class DashboardSection(
    val titleEn: String,
    val titleUr: String,
    val titleHi: String
) {
    OVERVIEW("Overview", "مجموعی سسٹم کی حقیقی حالت", "सिस्टम की वास्तविक स्थिति"),
    LIVE_AGENT("Live Agent", "اس وقت ایجنٹ کیا کر رہا ہے", "एजेंट अभी क्या कर रहा है"),
    TASK_CENTER("Task Center", "تمام کام اور ان کی پیش رفت", "सभी कार्य और उनकी प्रगति"),
    AGENT_TEAMS("Agent Teams", "فعال اور دستیاب ایجنٹس", "सक्रिय और उपलब्ध एजेंट्स"),
    APPROVALS("Approvals", "اجازت کی منتظر کام", "स्वीकृति के प्रतीक्षारत कार्य"),
    MODEL_MONITOR("Model Monitor", "API, Provider Health", "API और प्रदाता स्वास्थ्य"),
    PHONE_MONITOR("Phone Monitor", "موبائل کنٹرول اور Permissions", "मोबाइल कंट्रोल और अनुमतियां"),
    RESEARCH_CENTER("Research Center", "جاری اور مکمل تحقیقات", "जारी और पूर्ण शोध"),
    WORKSPACE("Workspace", "فائلیں اور Projects", "फ़ाइलें और प्रोजेक्ट्स"),
    AUTOMATION_CENTER("Automation Center", "شیڈول اور خودکار کام", "शेड्यूल और स्वचालित कार्य"),
    ACTIVITY_LOGS("Activity Logs", "تمام اہم کارروائیوں کا ریکارڈ", "सभी महत्वपूर्ण गतिविधियों का रिकॉर्ड"),
    DIAGNOSTICS("Diagnostics", "Errors, Performance", "त्रुटियां और प्रदर्शन");

    fun titleFor(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> titleUr
        AppLanguage.HINDI -> titleHi
        AppLanguage.ENGLISH -> titleEn
    }
}

data class LiveStepUi(
    val index: Int,
    val title: String,
    val status: String
)
