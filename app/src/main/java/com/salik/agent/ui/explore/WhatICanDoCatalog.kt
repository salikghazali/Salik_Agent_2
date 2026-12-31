package com.salik.agent.ui.explore

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.HomeRepairService
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PhonelinkSetup
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.ui.theme.PastelAmberBg
import com.salik.agent.ui.theme.PastelAmberInk
import com.salik.agent.ui.theme.PastelLavenderBg
import com.salik.agent.ui.theme.PastelLavenderInk
import com.salik.agent.ui.theme.PastelMintBg
import com.salik.agent.ui.theme.PastelMintInk
import com.salik.agent.ui.theme.PastelPinkBg
import com.salik.agent.ui.theme.PastelPinkInk
import com.salik.agent.ui.theme.PastelSkyBg
import com.salik.agent.ui.theme.PastelSkyInk

/**
 * All 7 "What I Can Do" categories matching Salik Agent's complete free template catalog.
 */
enum class TemplateCategory(
    val id: String,
    val labelEn: String,
    val labelUr: String,
    val labelHi: String,
    val badgeBg: Color,
    val badgeInk: Color,
    val icon: ImageVector
) {
    LIFESTYLE_SHOPPING(
        id = "lifestyle_shopping",
        labelEn = "Lifestyle & Shopping",
        labelUr = "طرزِ زندگی اور خریداری",
        labelHi = "जीवनशैली और खरीदारी",
        badgeBg = PastelSkyBg,
        badgeInk = PastelSkyInk,
        icon = Icons.Outlined.ShoppingCart
    ),
    FLOATING_WINDOW(
        id = "floating_window",
        labelEn = "Floating Window",
        labelUr = "فلوٹنگ ونڈو",
        labelHi = "फ़्लोटिंग विंडो",
        badgeBg = PastelLavenderBg,
        badgeInk = PastelLavenderInk,
        icon = Icons.Outlined.PhonelinkSetup
    ),
    NEWS_RESEARCH(
        id = "news_research",
        labelEn = "News & Research",
        labelUr = "خبریں اور تحقیق",
        labelHi = "समाचार और शोध",
        badgeBg = PastelAmberBg,
        badgeInk = PastelAmberInk,
        icon = Icons.Outlined.Newspaper
    ),
    COMMUNICATION(
        id = "communication",
        labelEn = "Communication",
        labelUr = "مواصلات",
        labelHi = "संचार",
        badgeBg = PastelMintBg,
        badgeInk = PastelMintInk,
        icon = Icons.Outlined.Email
    ),
    SCHEDULE_NOTES(
        id = "schedule_notes",
        labelEn = "Schedule & Notes",
        labelUr = "شیڈول اور نوٹس",
        labelHi = "शेड्यूल और नोट्स",
        badgeBg = PastelLavenderBg,
        badgeInk = PastelLavenderInk,
        icon = Icons.Outlined.CalendarMonth
    ),
    NUTRITION_EXERCISE(
        id = "nutrition_exercise",
        labelEn = "Nutrition & Exercise",
        labelUr = "غذا اور ورزش",
        labelHi = "पोषण और व्यायाम",
        badgeBg = PastelMintBg,
        badgeInk = PastelMintInk,
        icon = Icons.Outlined.FitnessCenter
    ),
    PHONE_MANAGEMENT(
        id = "phone_management",
        labelEn = "Phone Management",
        labelUr = "فون مینجمنٹ",
        labelHi = "फ़ोन प्रबंधन",
        badgeBg = PastelPinkBg,
        badgeInk = PastelPinkInk,
        icon = Icons.Outlined.Smartphone
    );

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> labelUr
        AppLanguage.HINDI -> labelHi
        AppLanguage.ENGLISH -> labelEn
    }
}

data class PromptTemplate(
    val id: String,
    val category: TemplateCategory,
    val icon: ImageVector,
    val titleEn: String,
    val titleUr: String,
    val titleHi: String,
    val descEn: String,
    val descUr: String,
    val descHi: String,
    val promptEn: String,
    val promptUr: String,
    val promptHi: String,
    val askFirst: Boolean = true,
    val isGuidedSetup: Boolean = false
) {
    fun title(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> titleUr
        AppLanguage.HINDI -> titleHi
        AppLanguage.ENGLISH -> titleEn
    }

    fun description(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> descUr
        AppLanguage.HINDI -> descHi
        AppLanguage.ENGLISH -> descEn
    }

    fun prompt(language: AppLanguage): String = when (language) {
        AppLanguage.URDU -> promptUr
        AppLanguage.HINDI -> promptHi
        AppLanguage.ENGLISH -> promptEn
    }

    val badgeBg: Color get() = category.badgeBg
    val badgeInk: Color get() = category.badgeInk
}

/**
 * 100% Free catalog of 52 high-precision, ask-first templates across 7 categories.
 * Strictly localized in English, Urdu (RTL), and Hindi (Devanagari).
 */
object WhatICanDoCatalog {

    val defaultFavoriteIds: Set<String> = setOf(
        "float_understand_page",
        "phone_status_check",
        "sched_upcoming_events",
        "comm_sort_emails",
        "life_travel_checklist"
    )

    val templates: List<PromptTemplate> = listOf(
        // =========================================================================
        // 1. Lifestyle & Shopping (12 templates)
        // =========================================================================
        PromptTemplate(
            id = "life_travel_checklist",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.Luggage,
            titleEn = "Make me a travel checklist",
            titleUr = "سفر کی چیک لسٹ بنائیں",
            titleHi = "मेरी यात्रा चेकलिस्ट बनाएं",
            descEn = "Use weather and itinerary to build a packing and pre-departure checklist.",
            descUr = "موسم اور سفری شیڈول کی بنیاد پر سامان اور روانگی کی فہرست تیار کریں۔",
            descHi = "मौसम और यात्रा कार्यक्रम के आधार पर पैकिंग और प्रस्थान चेकलिस्ट बनाएं।",
            promptEn = "Help me put together a travel checklist. If my travel dates or times, destination, or mode of transportation are unclear, ask me first. If I already have an itinerary, use it as your primary reference. Based on the weather and itinerary, list what to pack and a pre-departure checklist.",
            promptUr = "میرے لیے سفر کی مکمل چیک لسٹ تیار کریں۔ اگر سفر کی تاریخیں، وقت، منزل، یا سفر کا ذریعہ واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ اگر میرے پاس پہلے سے کوئی شیڈول (itinerary) موجود ہے تو اسے بنیادی حوالہ بنائیں۔ موسم اور شیڈول کی بنیاد پر سامان کی فہرست اور روانگی سے پہلے کے ضروری کام لکھیں۔",
            promptHi = "मेरी यात्रा के लिए एक चेकलिस्ट बनाने में मदद करें। यदि मेरी यात्रा की तारीखें, समय, गंतव्य या परिवहन का माध्यम स्पष्ट नहीं है, तो पहले मुझसे पूछें। यदि मेरे पास पहले से कोई यात्रा कार्यक्रम है, तो उसे मुख्य संदर्भ मानें। मौसम और यात्रा कार्यक्रम के आधार पर पैकिंग सूची और प्रस्थान-पूर्व चेकलिस्ट बनाएं।"
        ),
        PromptTemplate(
            id = "life_free_time",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.Explore,
            titleEn = "Plan an activity for my free time",
            titleUr = "فارغ وقت کی سرگرمی تجویز کریں",
            titleHi = "खाली समय के लिए गतिविधि सुझाएं",
            descEn = "One realistic outing tailored to your schedule, weather, and budget.",
            descUr = "موسم، بجٹ اور دستیاب وقت کے مطابق ایک قابلِ عمل تفریحی منصوبہ۔",
            descHi = "आपके समय, मौसम और बजट के अनुसार एक व्यावहारिक योजना।",
            promptEn = "Recommend an activity for my free time. If my availability, area, interests, or budget are unclear, ask me first. Take the weather and transportation options into account and start with one plan I can actually follow. Spell out the activity, schedule, estimated cost, and getting there.",
            promptUr = "میرے فارغ وقت کے لیے کوئی اچھی سرگرمی تجویز کریں۔ اگر میرا دستیاب وقت، علاقہ، دلچسپیاں یا بجٹ واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ موسم اور آمدورفت کی سہولت کو مدنظر رکھتے ہوئے ایک عملی منصوبہ دیں۔ اس سرگرمی کی تفصیل، وقت، متوقع خرچ اور وہاں پہنچنے کا طریقہ واضح لکھیں۔",
            promptHi = "मेरे खाली समय के लिए कोई गतिविधि सुझाएं। यदि मेरी उपलब्धता, क्षेत्र, रुचियां या बजट स्पष्ट नहीं है, तो पहले मुझसे पूछें। मौसम और परिवहन विकल्पों को ध्यान में रखते हुए एक व्यावहारिक योजना से शुरुआत करें। गतिविधि, समय-सारणी, अनुमानित लागत और वहां पहुंचने का तरीका स्पष्ट रूप से बताएं।"
        ),
        PromptTemplate(
            id = "life_compare_products",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.AutoMirrored.Outlined.CompareArrows,
            titleEn = "Compare products before buying",
            titleUr = "خریدنے سے پہلے موازنہ کریں",
            titleHi = "खरीदने से पहले उत्पादों की तुलना करें",
            descEn = "Weigh features, durability, and real value side by side.",
            descUr = "خصوصیات، پائیداری اور قیمت کا غیر جانبدار موازنہ کریں۔",
            descHi = "विशेषताओं, टिकाऊपन और कीमत की स्पष्ट तुलना करें।",
            promptEn = "Help me compare products before I buy. If the exact items, my budget, or top priorities are unclear, ask me first. Compare specs, durability, hidden costs, and warranty side by side, then give one clear recommendation and why.",
            promptUr = "خریداری سے پہلے مصنوعات کا موازنہ کرنے میں مدد کریں۔ اگر درست چیزوں کے نام، بجٹ یا میری ترجیحات واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ خصوصیات، پائیداری، اضافی اخراجات اور وارنٹی کا آمنے سامنے موازنہ کریں اور وجہ کے ساتھ ایک واضح مشورہ دیں۔",
            promptHi = "खरीदने से पहले उत्पादों की तुलना करने में मदद करें। यदि सटीक उत्पाद, बजट या मेरी मुख्य प्राथमिकताएं स्पष्ट नहीं हैं, तो पहले मुझसे पूछें। स्पेसिफिकेशन, टिकाऊपन, अतिरिक्त खर्च और वारंटी की तुलना करें और कारण सहित एक स्पष्ट सुझाव दें।"
        ),
        PromptTemplate(
            id = "life_gift_ideas",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.CardGiftcard,
            titleEn = "Suggest thoughtful gift ideas",
            titleUr = "مناسب تحفے تجویز کریں",
            titleHi = "उपहार के बेहतर सुझाव दें",
            descEn = "Personalized gift options matching the recipient and budget.",
            descUr = "شخصیت، موقع اور بجٹ کے مطابق بہترین تحفے منتخب کریں۔",
            descHi = "अवसर, पसंद और बजट के अनुसार उपयुक्त उपहार चुनें।",
            promptEn = "Suggest thoughtful gift ideas. If the occasion, recipient's interests, age group, or my budget are unclear, ask me first. Give 3 practical options at different price points and explain why each fits.",
            promptUr = "کوئی اچھا اور بامقصد تحفہ تجویز کریں۔ اگر موقع، لینے والے کی دلچسپیاں، عمر یا میرا بجٹ واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ مختلف قیمتوں میں 3 عملی تجاویز دیں اور بتائیں کہ ہر تحفہ کیوں مناسب ہے۔",
            promptHi = "अच्छे उपहार के सुझाव दें। यदि अवसर, प्राप्तकर्ता की रुचियां, आयु या मेरा बजट स्पष्ट नहीं है, तो पहले मुझसे पूछें। अलग-अलग कीमतों में 3 व्यावहारिक विकल्प दें और बताएं कि प्रत्येक क्यों उपयुक्त है।"
        ),
        PromptTemplate(
            id = "life_weekly_groceries",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.ShoppingCart,
            titleEn = "Build a weekly grocery list",
            titleUr = "ہفتہ وار راشن لسٹ بنائیں",
            titleHi = "साप्ताहिक किराना सूची बनाएं",
            descEn = "Organized by aisle with quantities and waste-free tips.",
            descUr = "مقدار اور شعبوں کے لحاظ سے منظم خریداری کی فہرست۔",
            descHi = "मात्रा और श्रेणी के अनुसार व्यवस्थित किराना सूची।",
            promptEn = "Create a weekly grocery list for me. If household size, planned meals, dietary preferences, or pantry items already at home are unclear, ask me first. Group items by store section with practical quantities to reduce food waste.",
            promptUr = "میرے لیے ہفتہ وار گروسری لسٹ تیار کریں۔ اگر افرادِ خانہ کی تعداد، متوقع کھانے، غذائی پسند یا گھر میں پہلے سے موجود اشیاء واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ ضیاع کم کرنے کے لیے اشیاء کو مقدار سمیت حصوں میں ترتیب دیں۔",
            promptHi = "मेरे लिए साप्ताहिक किराना सूची बनाएं। यदि परिवार के सदस्यों की संख्या, भोजन योजना, आहार प्राथमिकताएं या घर में पहले से मौजूद सामान स्पष्ट नहीं है, तो पहले मुझसे पूछें। बर्बादी कम करने के लिए वस्तुओं को अनुभाग और मात्रा के अनुसार सूचीबद्ध करें।"
        ),
        PromptTemplate(
            id = "life_budget_plan",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.AccountBalanceWallet,
            titleEn = "Create a simple monthly budget",
            titleUr = "آسان ماہانہ بجٹ بنائیں",
            titleHi = "सरल मासिक बजट बनाएं",
            descEn = "Split essentials, savings, and discretionary spending clearly.",
            descUr = "ضروریات، بچت اور روزمرہ اخراجات کی واضح تقسیم کریں۔",
            descHi = "जरूरी खर्च, बचत और अतिरिक्त खर्चों का स्पष्ट विभाजन करें।",
            promptEn = "Help me build a simple monthly budget. If my income, fixed bills, savings goals, or currency are unclear, ask me first. Break down essentials, savings, and flexible spending clearly and flag realistic cuts without altering any bank accounts.",
            promptUr = "میرے لیے آسان ماہانہ بجٹ بنانے میں مدد کریں۔ اگر میری آمدنی، مقررہ بل، بچت کا ہدف یا کرنسی واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ ضروری اخراجات، بچت اور دیگر اخراجات کو واضح تقسیم کریں اور بچت کے عملی طریقے بتائیں۔",
            promptHi = "सरल मासिक बजट बनाने में मेरी मदद करें। यदि मेरी आय, निश्चित बिल, बचत लक्ष्य या मुद्रा स्पष्ट नहीं है, तो पहले मुझसे पूछें। जरूरी खर्च, बचत और लचीले खर्च को स्पष्ट रूप से विभाजित करें और व्यावहारिक सुझाव दें।"
        ),
        PromptTemplate(
            id = "life_weekend_trip",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.Weekend,
            titleEn = "Plan a weekend getaway",
            titleUr = "ویک اینڈ سیر کا منصوبہ بنائیں",
            titleHi = "वीकेंड यात्रा की योजना बनाएं",
            descEn = "Simple day-by-day route with rest breaks and cost estimate.",
            descUr = "آرام دہ اوقات اور متوقع خرچ کے ساتھ مکمل دو روزہ منصوبہ۔",
            descHi = "आरामदायक समय और अनुमानित खर्च के साथ दो दिन की योजना।",
            promptEn = "Plan a relaxed weekend getaway for me. If my departure city, travel dates, budget, group size, or preferred pace are unclear, ask me first. Build a realistic day-by-day outline including travel times, meals, backup indoor options, and estimated costs.",
            promptUr = "میرے لیے پُرسکون ویک اینڈ ٹرپ کا منصوبہ بنائیں۔ اگر روانگی کا شہر، تاریخیں، بجٹ، افراد کی تعداد یا پسندیدہ رفتار واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ سفر کے وقت، کھانوں، متبادل انڈور آپشنز اور متوقع خرچ کے ساتھ روزانہ کا شیڈول دیں۔",
            promptHi = "मेरे लिए एक आरामदायक वीकेंड यात्रा की योजना बनाएं। यदि मेरा शहर, तारीखें, बजट, समूह का आकार या यात्रा की गति स्पष्ट नहीं है, तो पहले मुझसे पूछें। यात्रा समय, भोजन, वैकल्पिक इनडोर विकल्प और अनुमानित खर्च सहित दिन-वार योजना बनाएं।"
        ),
        PromptTemplate(
            id = "life_home_declutter",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.CleaningServices,
            titleEn = "Make a room decluttering plan",
            titleUr = "کمرے کی صفائی و ترتیب کا پلان",
            titleHi = "कमरा व्यवस्थित करने की योजना",
            descEn = "Bite-sized steps to sort, keep, donate, or discard calmly.",
            descUr = "مرحلہ وار ترتیب اور غیر ضروری سامان کم کرنے کا آسان طریقہ۔",
            descHi = "कदम-दर-कदम छँटाई और कमरा साफ करने की आसान योजना।",
            promptEn = "Help me declutter a room in manageable steps. If the room type, clutter level, available time, or storage goals are unclear, ask me first. Give a timed step-by-step plan using Keep, Donate, Relocate, and Discard piles.",
            promptUr = "کمرے کو آسان مراحل میں صاف اور منظم کرنے میں مدد کریں۔ اگر کمرے کی قسم، سامان کی مقدار، دستیاب وقت یا اسٹوریج کا ہدف واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ رکھنے، عطیہ کرنے، جگہ بدلنے اور ہٹانے کے اصول پر وقت کے ساتھ قدم بہ قدم پلان دیں۔",
            promptHi = "एक कमरे को आसान चरणों में व्यवस्थित करने में मदद करें। यदि कमरे का प्रकार, अव्यवस्था का स्तर, उपलब्ध समय या स्टोरेज लक्ष्य स्पष्ट नहीं है, तो पहले मुझसे पूछें। रखें, दान करें, जगह बदलें और हटाएं की श्रेणियों में समयबद्ध योजना दें।"
        ),
        PromptTemplate(
            id = "life_track_warranty",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
            titleEn = "Organize receipts & warranties",
            titleUr = "رسیدیں اور وارنٹی منظم کریں",
            titleHi = "रसीदें और वारंटी व्यवस्थित करें",
            descEn = "Turn purchase details into a clean expiry checklist.",
            descUr = "خریداری کی تفصیلات کو وارنٹی کی آخری تاریخ سمیت محفوظ کریں۔",
            descHi = "खरीद विवरण को समाप्ति तिथि के साथ व्यवस्थित सूची में बदलें।",
            promptEn = "Organize my product receipts and warranty details into a clean summary table. If purchase dates, warranty periods, store names, or serial numbers are missing, ask me first. Highlight which warranties expire soonest.",
            promptUr = "میری خریداری کی رسیدوں اور وارنٹی کی تفصیلات کو صاف جدول میں منظم کریں۔ اگر خریداری کی تاریخ، وارنٹی کی مدت، دکان کا نام یا سیریل نمبر نامکمل ہو تو پہلے مجھ سے پوچھیں۔ جلد ختم ہونے والی وارنٹی کو نمایاں کریں۔",
            promptHi = "मेरी खरीद रसीदों और वारंटी विवरण को एक साफ सारांश तालिका में व्यवस्थित करें। यदि खरीद की तारीख, वारंटी अवधि, स्टोर का नाम या सीरियल नंबर उपलब्ध नहीं है, तो पहले मुझसे पूछें। जल्द समाप्त होने वाली वारंटी को प्रमुखता से दिखाएं।"
        ),
        PromptTemplate(
            id = "life_deal_check",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.LocalOffer,
            titleEn = "Check if a discount is worth it",
            titleUr = "جانچیں کہ سیل یا آفر فائدہ مند ہے؟",
            titleHi = "जांचें कि छूट वास्तव में उपयोगी है या नहीं",
            descEn = "Spot real savings vs. impulse buys and hidden fees.",
            descUr = "حقیقی بچت اور اضافی شرائط یا غیر ضروری خریداری کی پہچان۔",
            descHi = "असली बचत और छिपे शुल्क या गैर-जरूरी खरीद की पहचान करें।",
            promptEn = "Help me evaluate whether a deal or discount is genuinely worth buying. If the normal price, discounted total with fees/shipping, return policy, or how urgently I need it is unclear, ask me first. Give a clear Buy, Wait, or Skip verdict with evidence.",
            promptUr = "مجھے یہ پرکھنے میں مدد کریں کہ کوئی ڈسکاؤنٹ یا آفر واقعی فائدہ مند ہے یا نہیں۔ اگر اصل قیمت، ڈیلیوری/ٹیکس سمیت کل قیمت، واپسی کی پالیسی یا میری ضرورت واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ واضح دلیل کے ساتھ بتائیں کہ خریدوں، انتظار کروں یا چھوڑ دوں۔",
            promptHi = "यह जांचने में मदद करें कि कोई छूट वास्तव में फायदेमंद है या नहीं। यदि सामान्य कीमत, शुल्क/शिपिंग सहित कुल कीमत, रिटर्न पॉलिसी या मेरी आवश्यकता स्पष्ट नहीं है, तो पहले मुझसे पूछें। कारण सहित स्पष्ट सुझाव दें: खरीदें, प्रतीक्षा करें या छोड़ दें।"
        ),
        PromptTemplate(
            id = "life_wardrobe_pack",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.Checkroom,
            titleEn = "Match outfits for an occasion",
            titleUr = "موقع کے مطابق لباس کا انتخاب",
            titleHi = "अवसर के अनुसार पहनावा चुनें",
            descEn = "Practical outfit ideas using clothes you already own.",
            descUr = "موجودہ کپڑوں، موسم اور تقریب کی مناسبت سے مشورہ۔",
            descHi = "मौजूदा कपड़ों, मौसम और अवसर के अनुसार पहनावे के सुझाव।",
            promptEn = "Help me choose an outfit for an upcoming occasion using what I already own. If the event dress code, weather, time of day, or colors I prefer are unclear, ask me first. Suggest 2 complete combinations with footwear and accessories.",
            promptUr = "میرے موجودہ کپڑوں میں سے آنے والی تقریب کے لیے لباس منتخب کرنے میں مدد کریں۔ اگر تقریب کا ماحول، موسم، دن یا رات کا وقت یا پسندیدہ رنگ واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ جوتوں اور ضروری لوازمات سمیت 2 مکمل تجاویز دیں۔",
            promptHi = "मेरे पास पहले से मौजूद कपड़ों से किसी अवसर के लिए पहनावा चुनने में मदद करें। यदि ड्रेस कोड, मौसम, दिन/रात का समय या पसंदीदा रंग स्पष्ट नहीं हैं, तो पहले मुझसे पूछें। फुटवियर और एक्सेसरीज सहित 2 पूर्ण संयोजन सुझाएं।"
        ),
        PromptTemplate(
            id = "life_home_maintenance",
            category = TemplateCategory.LIFESTYLE_SHOPPING,
            icon = Icons.Outlined.HomeRepairService,
            titleEn = "Schedule home maintenance",
            titleUr = "گھر کی دیکھ بھال کا شیڈول",
            titleHi = "घर के रखरखाव का शेड्यूल",
            descEn = "Preventive seasonal checks for appliances, AC, and safety.",
            descUr = "اے سی، آلات اور حفاظتی جانچ کا موسمی کیلنڈر۔",
            descHi = "एसी, उपकरणों और सुरक्षा के लिए मौसमी जांच सूची।",
            promptEn = "Build a preventive home maintenance checklist for the upcoming season. If my home type, climate, key appliances, or last service dates are unclear, ask me first. Separate quick DIY checks from tasks requiring a licensed technician.",
            promptUr = "آنے والے موسم کے لیے گھر کی دیکھ بھال کی احتیاطی چیک لسٹ بنائیں۔ اگر گھر کی قسم، موسم، اہم آلات یا پچھلی سروس کی تاریخیں واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ خود کیے جانے والے کام اور ماہر ٹیکنیشن کے کام الگ الگ لکھیں۔",
            promptHi = "आने वाले मौसम के लिए घर के रखरखाव की निवारक चेकलिस्ट बनाएं। यदि घर का प्रकार, जलवायु, मुख्य उपकरण या पिछली सर्विस की तारीख स्पष्ट नहीं है, तो पहले मुझसे पूछें। स्वयं करने योग्य जांच और तकनीशियन के कार्यों को अलग-अलग सूचीबद्ध करें।"
        ),

        // =========================================================================
        // 2. Floating Window (6 templates — guided setup, NO unauthorized screenshots!)
        // =========================================================================
        PromptTemplate(
            id = "float_understand_page",
            category = TemplateCategory.FLOATING_WINDOW,
            icon = Icons.Outlined.Summarize,
            titleEn = "Help me understand this page",
            titleUr = "اس صفحے کو سمجھنے میں مدد کریں",
            titleHi = "इस पेज को समझने में मदद करें",
            descEn = "Summarize what is on your current screen for quick clarity.",
            descUr = "موجودہ اسکرین کے اہم نکات کا فوری خلاصہ دیکھنے کی رہنمائی۔",
            descHi = "मौजूदा स्क्रीन की मुख्य जानकारी का त्वरित सारांश जानने का मार्गदर्शन।",
            promptEn = "For this task, only guide me through enabling the floating window and explain how to tap \"Summarize Screen\" on the page I want to summarize to view a summary of its content. Don't take screenshots or analyze the screen. End the task after explaining.",
            promptUr = "اس کام کے لیے صرف مجھے فلوٹنگ ونڈو فعال کرنے کا طریقہ بتائیں اور سمجھائیں کہ جس صفحے کا خلاصہ چاہیے وہاں \"اسکرین کا خلاصہ\" (Summarize Screen) کیسے دبانا ہے۔ کوئی اسکرین شاٹ نہ لیں اور نہ ہی اسکرین کا تجزیہ کریں۔ سمجھانے کے بعد کام ختم کر دیں۔",
            promptHi = "इस कार्य के लिए केवल मुझे फ़्लोटिंग विंडो चालू करने की प्रक्रिया बताएं और समझाएं कि जिस पेज का सारांश चाहिए, उस पर \"Summarize Screen\" कैसे टैप करें। कोई स्क्रीनशॉट न लें और न ही स्क्रीन का विश्लेषण करें। समझाने के बाद कार्य समाप्त कर दें।",
            askFirst = false,
            isGuidedSetup = true
        ),
        PromptTemplate(
            id = "float_add_todo",
            category = TemplateCategory.FLOATING_WINDOW,
            icon = Icons.AutoMirrored.Outlined.ListAlt,
            titleEn = "Add items from my screen to my to-do list",
            titleUr = "اسکرین سے ٹو ڈو لسٹ میں شامل کریں",
            titleHi = "स्क्रीन से टू-डू सूची में जोड़ें",
            descEn = "Identify action items on screen and save them after confirmation.",
            descUr = "اسکرین پر موجود کام کو وقت سمیت ٹو ڈو یا آئیڈیا کے طور پر محفوظ کرنے کی رہنمائی۔",
            descHi = "स्क्रीन के कार्यों को समय के साथ टू-डू या विचार के रूप में सहेजने का मार्गदर्शन।",
            promptEn = "For this task, only guide me through enabling the floating window and explain how to use \"Add To-Do\": save the item as a to-do if the content includes a time, or as an idea if it doesn't. Don't ask me to provide a time. Don't take screenshots, and end once explained.",
            promptUr = "اس کام کے لیے صرف مجھے فلوٹنگ ونڈو فعال کرنے کا طریقہ بتائیں اور سمجھائیں کہ \"Add To-Do\" کیسے استعمال کرنا ہے: اگر مواد میں وقت لکھا ہو تو اسے ٹو ڈو کے طور پر، ورنہ ایک آئیڈیا کے طور پر محفوظ کیا جائے گا۔ مجھ سے وقت نہ مانگیں۔ کوئی اسکرین شاٹ نہ لیں اور سمجھانے کے بعد ختم کر دیں۔",
            promptHi = "इस कार्य के लिए केवल मुझे फ़्लोटिंग विंडो चालू करने की प्रक्रिया बताएं और समझाएं कि \"Add To-Do\" का उपयोग कैसे करें: यदि सामग्री में समय है तो उसे टू-डू के रूप में, अन्यथा विचार के रूप में सहेजें। मुझसे समय न पूछें। कोई स्क्रीनशॉट न लें और समझाने के बाद समाप्त कर दें।",
            askFirst = false,
            isGuidedSetup = true
        ),
        PromptTemplate(
            id = "float_capture_inspiration",
            category = TemplateCategory.FLOATING_WINDOW,
            icon = Icons.Outlined.Lightbulb,
            titleEn = "Capture inspiration from my screen",
            titleUr = "اسکرین سے آئیڈیاز محفوظ کریں",
            titleHi = "स्क्रीन से विचार सहेजें",
            descEn = "Organize and save ideas from what you are viewing and your notes.",
            descUr = "موجودہ اسکرین اور اپنے خیالات کو منظم آئیڈیا کے طور پر محفوظ کرنے کی رہنمائی۔",
            descHi = "स्क्रीन की सामग्री और अपने विचारों को व्यवस्थित करने का मार्गदर्शन।",
            promptEn = "For this task, only guide me through enabling the floating window and explain how to tap \"Capture Inspiration\" to save what's on a page together with my own notes. Don't take screenshots or analyze the screen. End the task after explaining.",
            promptUr = "اس کام کے لیے صرف مجھے فلوٹنگ ونڈو فعال کرنے کا طریقہ بتائیں اور سمجھائیں کہ صفحے سے آئیڈیاز اور اپنے نوٹس محفوظ کرنے کے لیے \"Capture Inspiration\" کیسے استعمال کریں۔ کوئی اسکرین شاٹ نہ لیں اور نہ ہی اسکرین کا تجزیہ کریں۔ سمجھانے کے بعد ختم کر دیں۔",
            promptHi = "इस कार्य के लिए केवल मुझे फ़्लोटिंग विंडो चालू करने की प्रक्रिया बताएं और समझाएं कि किसी पेज की प्रेरणा और अपने नोट्स सहेजने के लिए \"Capture Inspiration\" कैसे टैप करें। कोई स्क्रीनशॉट न लें और न ही स्क्रीन का विश्लेषण करें। समझाने के बाद समाप्त कर दें।",
            askFirst = false,
            isGuidedSetup = true
        ),
        PromptTemplate(
            id = "float_extract_text",
            category = TemplateCategory.FLOATING_WINDOW,
            icon = Icons.Outlined.TextFields,
            titleEn = "Extract text from my screen",
            titleUr = "اسکرین سے تحریر نکالیں",
            titleHi = "स्क्रीन से टेक्स्ट निकालें",
            descEn = "Extract visible text exactly as written so it is easy to copy.",
            descUr = "اسکرین پر لکھی تحریر کو کاپی کرنے کے قابل متن میں نکالنے کی رہنمائی۔",
            descHi = "स्क्रीन पर लिखे टेक्स्ट को कॉपी करने के लिए निकालने का मार्गदर्शन।",
            promptEn = "For this task, only guide me through enabling the floating window and explain how to tap \"Extract Text\" when I want to copy text from a screen cleanly as written. Don't take screenshots or analyze the screen. End the task after explaining.",
            promptUr = "اس کام کے لیے صرف مجھے فلوٹنگ ونڈو فعال کرنے کا طریقہ بتائیں اور سمجھائیں کہ اسکرین کی تحریر جوں کی توں کاپی کرنے کے لیے \"Extract Text\" کیسے استعمال کریں۔ کوئی اسکرین شاٹ نہ لیں اور نہ ہی اسکرین کا تجزیہ کریں۔ سمجھانے کے بعد ختم کر دیں۔",
            promptHi = "इस कार्य के लिए केवल मुझे फ़्लोटिंग विंडो चालू करने की प्रक्रिया बताएं और समझाएं कि स्क्रीन का टेक्स्ट ज्यों का त्यों कॉपी करने के लिए \"Extract Text\" कैसे टैप करें। कोई स्क्रीनशॉट न लें और न ही स्क्रीन का विश्लेषण करें। समझाने के बाद समाप्त कर दें।",
            askFirst = false,
            isGuidedSetup = true
        ),
        PromptTemplate(
            id = "float_navigate_address",
            category = TemplateCategory.FLOATING_WINDOW,
            icon = Icons.Outlined.Navigation,
            titleEn = "Navigate to the address on my screen",
            titleUr = "اسکرین کے پتے پر نیویگیشن",
            titleHi = "स्क्रीन के पते पर नेविगेट करें",
            descEn = "Spot a destination address and start maps only after you confirm.",
            descUr = "پتہ پہچان کر آپ کی تصدیق کے بعد نیویگیشن شروع کرنے کی رہنمائی۔",
            descHi = "पता पहचानकर आपकी पुष्टि के बाद नेविगेशन शुरू करने का मार्गदर्शन।",
            promptEn = "For this task, only guide me through enabling the floating window and explain how \"Navigate Address\" detects a destination and asks me to verify and confirm before opening Maps. Don't take screenshots or analyze the screen. End the task after explaining.",
            promptUr = "اس کام کے لیے صرف مجھے فلوٹنگ ونڈو فعال کرنے کا طریقہ بتائیں اور سمجھائیں کہ \"Navigate Address\" پتہ پہچان کر میپس کھولنے سے پہلے تصدیق کیسے مانگتا ہے۔ کوئی اسکرین شاٹ نہ لیں اور نہ ہی اسکرین کا تجزیہ کریں۔ سمجھانے کے بعد ختم کر دیں۔",
            promptHi = "इस कार्य के लिए केवल मुझे फ़्लोटिंग विंडो चालू करने की प्रक्रिया बताएं और समझाएं कि \"Navigate Address\" पता पहचानकर मैप्स खोलने से पहले मेरी पुष्टि कैसे लेता है। कोई स्क्रीनशॉट न लें और न ही स्क्रीन का विश्लेषण करें। समझाने के बाद समाप्त कर दें।",
            askFirst = false,
            isGuidedSetup = true
        ),
        PromptTemplate(
            id = "float_translate_screen",
            category = TemplateCategory.FLOATING_WINDOW,
            icon = Icons.Outlined.Translate,
            titleEn = "Translate text on my screen",
            titleUr = "اسکرین کی تحریر کا ترجمہ کریں",
            titleHi = "स्क्रीन के टेक्स्ट का अनुवाद करें",
            descEn = "Translate screen text while keeping key details easy to compare.",
            descUr = "اہم تفصیلات محفوظ رکھتے ہوئے اسکرین کا ترجمہ کرنے کی رہنمائی۔",
            descHi = "मुख्य जानकारी सुरक्षित रखते हुए स्क्रीन का अनुवाद करने का मार्गदर्शन।",
            promptEn = "For this task, only guide me through enabling the floating window and explain how to tap \"Translate Screen\" to translate text into Urdu, Hindi, or English while keeping key numbers and names intact. Don't take screenshots or analyze the screen. End the task after explaining.",
            promptUr = "اس کام کے لیے صرف مجھے فلوٹنگ ونڈو فعال کرنے کا طریقہ بتائیں اور سمجھائیں کہ نام اور اعداد برقرار رکھتے ہوئے اردو، ہندی یا انگریزی میں ترجمہ کرنے کے لیے \"Translate Screen\" کیسے دبائیں۔ کوئی اسکرین شاٹ نہ لیں اور نہ ہی اسکرین کا تجزیہ کریں۔ سمجھانے کے بعد ختم کر دیں۔",
            promptHi = "इस कार्य के लिए केवल मुझे फ़्लोटिंग विंडो चालू करने की प्रक्रिया बताएं और समझाएं कि नाम और संख्याएं सुरक्षित रखते हुए हिंदी, उर्दू या अंग्रेज़ी में अनुवाद के लिए \"Translate Screen\" कैसे टैप करें। कोई स्क्रीनशॉट न लें और न ही स्क्रीन का विश्लेषण करें। समझाने के बाद समाप्त कर दें।",
            askFirst = false,
            isGuidedSetup = true
        ),

        // =========================================================================
        // 3. News & Research (9 templates)
        // =========================================================================
        PromptTemplate(
            id = "news_catch_up_topic",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.Outlined.Newspaper,
            titleEn = "Catch up on a topic",
            titleUr = "کسی موضوع کی تازہ خبریں",
            titleHi = "किसी विषय की ताज़ा खबरें",
            descEn = "Verified updates with duplicate stories merged and sources cited.",
            descUr = "مستند ذرائع اور حوالوں کے ساتھ تازہ ترین خبروں کا خلاصہ۔",
            descHi = "विश्वसनीय स्रोतों और तिथियों के साथ ताज़ा अपडेट का सारांश।",
            promptEn = "Summarize recent news on a topic I follow. If the topic, focus, or date range is unclear, ask me first. Prioritize official announcements, primary sources, and reliable reporting. Combine duplicate coverage, summarize key developments and their dates, and cite sources.",
            promptUr = "میری دلچسپی کے موضوع پر حالیہ خبروں کا خلاصہ دیں۔ اگر موضوع، خاص زاویہ یا تاریخوں کی حد واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ سرکاری اعلانات، بنیادی ذرائع اور مستند رپورٹنگ کو ترجیح دیں۔ دہرائی گئی خبروں کو یکجا کر کے اہم واقعات، تاریخیں اور حوالہ جات (sources) درج کریں۔",
            promptHi = "मेरे चुने हुए विषय पर हाल की खबरों का सारांश दें। यदि विषय, मुख्य बिंदु या तारीख की सीमा स्पष्ट नहीं है, तो पहले मुझसे पूछें। आधिकारिक घोषणाओं, प्राथमिक स्रोतों और विश्वसनीय रिपोर्टिंग को प्राथमिकता दें। दोहराई गई खबरों को मिलाकर मुख्य घटनाक्रम, तारीखें और स्रोत सूचीबद्ध करें।"
        ),
        PromptTemplate(
            id = "news_competitors",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.Outlined.QueryStats,
            titleEn = "See what's changed with competitors",
            titleUr = "مقابلہ کرنے والوں کی تازہ تبدیلیاں",
            titleHi = "प्रतिस्पर्धियों के हालिया बदलाव देखें",
            descEn = "Track products, pricing, hiring, and launches with citations.",
            descUr = "مصنوعات، قیمتوں اور مارکیٹ سرگرمیوں میں تبدیلیوں کا جائزہ۔",
            descHi = "उत्पादों, कीमतों, भर्ती और बाज़ार गतिविधियों का सारांश।",
            promptEn = "Summarize recent changes among my competitors. If the competitors, areas to compare, or date range are unclear, ask me first. Prioritize official information about products, pricing, hiring, and market activity. Show what changed, when it happened, and cite sources.",
            promptUr = "میرے حریفوں (competitors) کی حالیہ تبدیلیوں کا خلاصہ پیش کریں۔ اگر حریفوں کے نام، موازنے کے پہلو یا تاریخوں کی حد واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ مصنوعات، قیمتوں، بھرتیوں اور مارکیٹ سرگرمیوں کی سرکاری معلومات کو ترجیح دیں۔ بتائیں کہ کیا بدلا، کب ہوا، اور ذرائع کے حوالے دیں۔",
            promptHi = "मेरे प्रतिस्पर्धियों में हालिया बदलावों का सारांश दें। यदि प्रतिस्पर्धियों के नाम, तुलना के क्षेत्र या तारीख की सीमा स्पष्ट नहीं है, तो पहले मुझसे पूछें। उत्पादों, कीमतों, भर्ती और बाज़ार गतिविधियों की आधिकारिक जानकारी को प्राथमिकता दें। बताएं कि क्या बदला, कब हुआ और स्रोत उद्धृत करें।"
        ),
        PromptTemplate(
            id = "news_daily_briefing",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.Outlined.NotificationsActive,
            titleEn = "Build my daily news briefing",
            titleUr = "میری روزانہ کی خبرنامہ بریفنگ",
            titleHi = "मेरा दैनिक समाचार ब्रीफिंग बनाएं",
            descEn = "5 concise top stories tailored to your interests and region.",
            descUr = "آپ کے علاقے اور دلچسپیوں کے مطابق 5 مختصر اہم خبریں۔",
            descHi = "आपके क्षेत्र और रुचियों के अनुसार 5 संक्षिप्त मुख्य समाचार।",
            promptEn = "Prepare a concise 5-story daily news briefing for me. If my region, preferred language, or topics of interest are unclear, ask me first. Separate verified facts from commentary and include source links and publication dates.",
            promptUr = "میرے لیے 5 اہم خبروں پر مشتمل مختصر روزانہ بریفنگ تیار کریں۔ اگر میرا علاقہ، پسندیدہ زبان یا دلچسپی کے موضوعات واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ مصدقہ حقائق کو تجزیے سے الگ رکھیں اور ذرائع و تاریخیں شامل کریں۔",
            promptHi = "मेरे लिए 5 मुख्य खबरों का संक्षिप्त दैनिक ब्रीफिंग तैयार करें। यदि मेरा क्षेत्र, पसंदीदा भाषा या रुचि के विषय स्पष्ट नहीं हैं, तो पहले मुझसे पूछें। सत्यापित तथ्यों को राय से अलग रखें और स्रोत लिंक व तारीखें जोड़ें।"
        ),
        PromptTemplate(
            id = "news_fact_check",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.AutoMirrored.Outlined.FactCheck,
            titleEn = "Fact-check a claim or headline",
            titleUr = "کسی دعوے یا خبر کی تصدیق کریں",
            titleHi = "किसी दावे या खबर की तथ्य-जांच करें",
            descEn = "Verify evidence from primary sources before you share.",
            descUr = "شیئر کرنے سے پہلے مستند ذرائع سے سچائی کی جانچ کریں۔",
            descHi = "शेयर करने से पहले प्राथमिक स्रोतों से सत्यता जांचें।",
            promptEn = "Fact-check the claim or headline I share. If the exact statement, date, or source link is missing, ask me first. Look for primary evidence, point out what is confirmed versus unverified or misleading, and cite every source.",
            promptUr = "میرے دیے ہوئے دعوے یا ہیڈلائن کی تصدیق کریں۔ اگر درست بیان، تاریخ یا اصل حوالہ غائب ہو تو پہلے مجھ سے پوچھیں۔ بنیادی شواہد کی جانچ کریں، واضح کریں کہ کیا تصدیق شدہ ہے اور کیا غیر مصدقہ یا گمراہ کن ہے، اور ذرائع درج کریں۔",
            promptHi = "मेरे साझा किए गए दावे या हेडलाइन की तथ्य-जांच करें। यदि सटीक कथन, तारीख या स्रोत लिंक उपलब्ध नहीं है, तो पहले मुझसे पूछें। प्राथमिक प्रमाण खोजें, स्पष्ट करें कि क्या पुष्ट है और क्या असत्यापित या भ्रामक है, और स्रोत उद्धृत करें।"
        ),
        PromptTemplate(
            id = "news_research_summary",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            titleEn = "Summarize a paper or article",
            titleUr = "مضمون یا تحقیق کا خلاصہ نکالیں",
            titleHi = "शोध पत्र या लेख का सारांश बनाएं",
            descEn = "Key findings, method, limits, and practical takeaways.",
            descUr = "اہم نتائج، طریقہ کار، حدود اور عملی نکات واضح کریں۔",
            descHi = "मुख्य निष्कर्ष, विधि, सीमाएं और व्यावहारिक सीख निकालें।",
            promptEn = "Summarize the article or research paper I provide. If the text, link, or reading focus is missing, ask me first. Structure it into: Main Question, Key Findings, Methodology, Limitations, and Practical Takeaways.",
            promptUr = "میرے دیے گئے مضمون یا تحقیقی مقالے کا خلاصہ تیار کریں۔ اگر متن، لنک یا مطلوبہ پہلو واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ اسے بنیادی سوال، اہم نتائج، طریقہ کار، حدود اور عملی نکات میں ترتیب دیں۔",
            promptHi = "मेरे दिए गए लेख या शोध पत्र का सारांश दें। यदि पाठ, लिंक या अध्ययन का उद्देश्य स्पष्ट नहीं है, तो पहले मुझसे पूछें। इसे मुख्य प्रश्न, प्रमुख निष्कर्ष, कार्यप्रणाली, सीमाएं और व्यावहारिक सीख में विभाजित करें।"
        ),
        PromptTemplate(
            id = "news_market_trends",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            titleEn = "Spot key industry trends",
            titleUr = "صنعت کے اہم رجحانات کا جائزہ",
            titleHi = "प्रमुख उद्योग रुझान जानें",
            descEn = "Emerging shifts backed by dates and reliable reporting.",
            descUr = "مستند اعدادوشمار اور تاریخوں کی روشنی میں نئے رجحانات۔",
            descHi = "विश्वसनीय डेटा और तारीखों के साथ उभरते रुझान।",
            promptEn = "Identify key recent trends in my field or industry. If the industry, target region, or timeframe is unclear, ask me first. Group findings by opportunity vs. risk and support each trend with dated evidence and sources.",
            promptUr = "میرے شعبے یا صنعت کے حالیہ اہم رجحانات واضح کریں۔ اگر شعبہ، علاقہ یا دورانیہ واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ نتائج کو مواقع اور خطرات میں الگ کریں اور ہر نکتے کو تاریخ شدہ حوالوں کے ساتھ پیش کریں۔",
            promptHi = "मेरे क्षेत्र या उद्योग में हाल के प्रमुख रुझान बताएं। यदि उद्योग, क्षेत्र या समयसीमा स्पष्ट नहीं है, तो पहले मुझसे पूछें। निष्कर्षों को अवसर और जोखिम में बांटें और हर बिंदु को प्रमाण व स्रोतों के साथ समर्थित करें।"
        ),
        PromptTemplate(
            id = "news_pros_cons",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.AutoMirrored.Outlined.CompareArrows,
            titleEn = "Weigh pros and cons of a decision",
            titleUr = "کسی فیصلے کے فوائد اور نقصانات",
            titleHi = "किसी निर्णय के लाभ और हानि तौलें",
            descEn = "Balanced matrix showing risks, reversibility, and evidence.",
            descUr = "خطرات، شواہد اور متبادل کے ساتھ متوازن تجزیہ۔",
            descHi = "जोखिम, प्रमाण और विकल्पों के साथ संतुलित विश्लेषण।",
            promptEn = "Help me weigh the pros and cons of an important decision. If the options, my constraints, or desired outcome are unclear, ask me first. List evidence-based pros, cons, risks, and what information is still missing before choosing.",
            promptUr = "ایک اہم فیصلے کے فوائد اور نقصانات کا جائزہ لینے میں مدد کریں۔ اگر تمام آپشنز، میری مجبوریاں یا مطلوبہ نتیجہ واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ شواہد پر مبنی فائدے، نقصان، خطرات اور کمی رہ جانے والی معلومات واضح کریں۔",
            promptHi = "एक महत्वपूर्ण निर्णय के लाभ और हानि तौलने में मदद करें। यदि विकल्प, मेरी सीमाएं या अपेक्षित परिणाम स्पष्ट नहीं हैं, तो पहले मुझसे पूछें। प्रमाण-आधारित लाभ, हानि, जोखिम और अभी आवश्यक जानकारी सूचीबद्ध करें।"
        ),
        PromptTemplate(
            id = "news_explain_simple",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.Outlined.Lightbulb,
            titleEn = "Explain a complex topic simply",
            titleUr = "مشکل موضوع کو آسان الفاظ میں سمجھیں",
            titleHi = "जटिल विषय को सरल शब्दों में समझें",
            descEn = "Clear step-by-step guide with everyday analogies.",
            descUr = "روزمرہ مثالوں کے ساتھ قدم بہ قدم سادہ وضاحت۔",
            descHi = "रोज़मर्रा के उदाहरणों के साथ चरण-दर-चरण सरल व्याख्या।",
            promptEn = "Explain a complex topic to me in plain language. If the topic, my current knowledge level, or preferred depth is unclear, ask me first. Use a short overview, one everyday analogy, and a 3-point summary.",
            promptUr = "کسی مشکل موضوع کو آسان اور سادہ الفاظ میں سمجھائیں۔ اگر موضوع، میری موجودہ واقفیت یا تفصیل کی حد واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ مختصر تعارف، ایک روزمرہ مثال اور 3 نکاتی خلاصہ دیں۔",
            promptHi = "किसी जटिल विषय को सरल भाषा में समझाएं। यदि विषय, मेरा वर्तमान स्तर या अपेक्षित गहराई स्पष्ट नहीं है, तो पहले मुझसे पूछें। संक्षिप्त परिचय, एक दैनिक उदाहरण और 3-बिंदु सारांश दें।"
        ),
        PromptTemplate(
            id = "news_source_timeline",
            category = TemplateCategory.NEWS_RESEARCH,
            icon = Icons.Outlined.Timeline,
            titleEn = "Build a timeline of an event",
            titleUr = "کسی واقعے کا زمانی خاکہ بنائیں",
            titleHi = "किसी घटना की समयरेखा बनाएं",
            descEn = "Chronological milestones separating confirmed facts from rumors.",
            descUr = "تاریخ کے لحاظ سے تصدیق شدہ واقعات کی ترتیب۔",
            descHi = "तारीखों के क्रम में पुष्ट घटनाओं की स्पष्ट समयरेखा।",
            promptEn = "Build a chronological timeline of an ongoing or past event. If the event name, start date, or scope is unclear, ask me first. Keep dates exact, separate verified milestones from disputed claims, and cite sources.",
            promptUr = "کسی حالیہ یا ماضی کے واقعے کی تاریخ وار ٹائم لائن تیار کریں۔ اگر واقعے کا نام، آغاز کی تاریخ یا دائرہ کار واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ تاریخیں درست رکھیں، مصدقہ مراحل کو غیر مصدقہ باتوں سے الگ کریں اور ذرائع درج کریں۔",
            promptHi = "किसी घटना की कालानुक्रमिक समयरेखा बनाएं। यदि घटना का नाम, प्रारंभ तिथि या दायरा स्पष्ट नहीं है, तो पहले मुझसे पूछें। तारीखें सटीक रखें, पुष्ट घटनाओं को विवादित दावों से अलग रखें और स्रोत उद्धृत करें।"
        ),

        // =========================================================================
        // 4. Communication (8 templates)
        // =========================================================================
        PromptTemplate(
            id = "comm_sort_emails",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.Outlined.MarkEmailRead,
            titleEn = "Sort my new emails",
            titleUr = "نئی ای میلز کی درجہ بندی کریں",
            titleHi = "मेरी नई ईमेल छाँटें",
            descEn = "Group into reply, action, awaiting outcome, and info only.",
            descUr = "جواب طلب، کام طلب، زیرِ التوا اور معلوماتی حصوں میں ترتیب دیں۔",
            descHi = "उत्तर आवश्यक, कार्रवाई, प्रतीक्षारत और केवल सूचना में विभाजित करें।",
            promptEn = "Summarize my newly received emails. If the mailbox or date range is unclear, ask me first. Sort them into four categories: needs a reply, needs action, awaiting an outcome, and for information only. Summarize the main points, preserve any deadlines or senders, and highlight urgent items.",
            promptUr = "میری نئی موصول ہونے والی ای میلز کا خلاصہ پیش کریں۔ اگر میل باکس یا تاریخوں کی حد واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ انہیں چار حصوں میں ترتیب دیں: جواب طلب، اقدام طلب، نتیجے کی منتظر، اور صرف معلومات کے لیے۔ اہم نکات، بھیجنے والوں کے نام اور آخری تاریخیں محفوظ رکھیں اور فوری نوعیت کی ای میلز نمایاں کریں۔",
            promptHi = "मेरी नई प्राप्त ईमेल का सारांश दें। यदि मेलबॉक्स या तारीख की सीमा स्पष्ट नहीं है, तो पहले मुझसे पूछें। उन्हें चार श्रेणियों में बांटें: उत्तर आवश्यक, कार्रवाई आवश्यक, परिणाम की प्रतीक्षा, और केवल जानकारी के लिए। मुख्य बिंदु, प्रेषक और समयसीमा सुरक्षित रखें और ज़रूरी ईमेल को प्रमुखता से दिखाएं।"
        ),
        PromptTemplate(
            id = "comm_draft_reply",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.AutoMirrored.Outlined.Reply,
            titleEn = "Draft an email reply",
            titleUr = "ای میل کا جواب تحریر کریں",
            titleHi = "ईमेल का उत्तर ड्राफ्ट करें",
            descEn = "Draft from the full thread and flag anything needing confirmation.",
            descUr = "مکمل سلسلہ دیکھ کر شائستہ جواب بنائیں اور بھیجنے سے پہلے تصدیق مانگیں۔",
            descHi = "पूरे थ्रेड के आधार पर उत्तर बनाएं और भेजने से पहले पुष्टि के लिए चिह्नित करें।",
            promptEn = "Draft a reply based on the email thread. If it's unclear which email to reply to, what I want to convey, or what key details to include, ask me first. Keep the tone concise and appropriate, answer any questions that need a response, and flag anything needing my confirmation before sending.",
            promptUr = "ای میل تھریڈ کی بنیاد پر جواب کا مسودہ تیار کریں۔ اگر یہ واضح نہ ہو کہ کس ای میل کا جواب دینا ہے، کیا پیغام پہنچانا ہے، یا کون سی اہم تفصیل شامل کرنی ہے تو پہلے مجھ سے پوچھیں۔ لہجہ مختصر اور شائستہ رکھیں، تمام سوالات کے جواب دیں اور بھیجنے سے پہلے تصدیق طلب نکات نمایاں کریں۔",
            promptHi = "ईमेल थ्रेड के आधार पर उत्तर का ड्राफ्ट तैयार करें। यदि यह स्पष्ट नहीं है कि किस ईमेल का उत्तर देना है, मैं क्या कहना चाहता हूँ, या कौन सी मुख्य जानकारी शामिल करनी है, तो पहले मुझसे पूछें। भाषा संक्षिप्त और उपयुक्त रखें, जरूरी प्रश्नों का उत्तर दें और भेजने से पहले पुष्टि योग्य बिंदु चिह्नित करें।"
        ),
        PromptTemplate(
            id = "comm_polite_message",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.AutoMirrored.Outlined.Chat,
            titleEn = "Write a polite message",
            titleUr = "شائستہ پیغام تحریر کریں",
            titleHi = "विनम्र संदेश लिखें",
            descEn = "Clear Urdu, Hindi, or English messages without awkward wording.",
            descUr = "اردو، ہندی یا انگریزی میں فطری اور مؤدب پیغام تیار کریں۔",
            descHi = "उर्दू, हिंदी या अंग्रेज़ी में स्वाभाविक और विनम्र संदेश तैयार करें।",
            promptEn = "Draft a polite message for SMS, WhatsApp, or chat. If the recipient relationship, language (Urdu, Hindi, or English), or key message is unclear, ask me first. Never send automatically—show the draft for my review.",
            promptUr = "ایس ایم ایس، واٹس ایپ یا چیٹ کے لیے شائستہ پیغام تیار کریں۔ اگر مخاطب سے تعلق، زبان (اردو، ہندی یا انگریزی) یا اصل بات واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ خودکار نہ بھیجیں، پہلے مجھے مسودہ دکھائیں۔",
            promptHi = "एसएमएस, व्हाट्सएप या चैट के लिए विनम्र संदेश लिखें। यदि प्राप्तकर्ता से संबंध, भाषा (हिंदी, उर्दू या अंग्रेज़ी) या मुख्य बात स्पष्ट नहीं है, तो पहले मुझसे पूछें। स्वतः न भेजें—पहले मुझे ड्राफ्ट दिखाएं।"
        ),
        PromptTemplate(
            id = "comm_follow_up",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.Outlined.Schedule,
            titleEn = "Draft a gentle follow-up note",
            titleUr = "نرم فالو اپ پیغام لکھیں",
            titleHi = "विनम्र फ़ॉलो-अप संदेश लिखें",
            descEn = "Check in respectfully on an unanswered request or quote.",
            descUr = "جواب نہ ملنے پر شائستہ انداز میں یاد دہانی کا پیغام۔",
            descHi = "बिना उत्तर वाले अनुरोध पर सम्मानजनक रिमाइंडर संदेश।",
            promptEn = "Draft a polite follow-up message for an unanswered request. If the context, previous send date, or desired next step is unclear, ask me first. Keep it brief, respectful, and pressure-free.",
            promptUr = "ایسے پیغام یا درخواست کے لیے شائستہ فالو اپ تحریر کریں جس کا جواب نہیں آیا۔ اگر پس منظر، پچھلے رابطے کی تاریخ یا مطلوبہ اگلا قدم واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ لہجہ مختصر، باادب اور بغیر دباؤ کے رکھیں۔",
            promptHi = "किसी अनुत्तरित अनुरोध के लिए विनम्र फ़ॉलो-अप संदेश ड्राफ्ट करें। यदि संदर्भ, पिछली तारीख या अगला कदम स्पष्ट नहीं है, तो पहले मुझसे पूछें। इसे संक्षिप्त और सम्मानजनक रखें।"
        ),
        PromptTemplate(
            id = "comm_rewrite_tone",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.Outlined.EditNote,
            titleEn = "Polish the tone of my draft",
            titleUr = "اپنی تحریر کا لہجہ بہتر بنائیں",
            titleHi = "अपने ड्राफ्ट का लहजा निखारें",
            descEn = "Refine clarity, warmth, or firmness while preserving meaning.",
            descUr = "مطلب بدلے بغیر زبان کو صاف، پُروقار یا شائستہ بنائیں۔",
            descHi = "अर्थ बदले बिना भाषा को स्पष्ट और प्रभावी बनाएं।",
            promptEn = "Rewrite my draft to improve clarity and tone. If the text or desired tone (formal, warm, firm, or concise) is unclear, ask me first. Keep every fact unchanged and show what you improved.",
            promptUr = "وضاحت اور لہجہ بہتر بنانے کے لیے میری تحریر دوبارہ لکھیں۔ اگر متن یا مطلوبہ لہجہ (باضابطہ، نرم، مضبوط یا مختصر) واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ حقائق تبدیل نہ کریں اور بتائیں کہ کیا بہتر کیا گیا۔",
            promptHi = "स्पष्टता और लहजे में सुधार के लिए मेरे ड्राफ्ट को फिर से लिखें। यदि पाठ या अपेक्षित लहजा (औपचारिक, विनम्र, दृढ़ या संक्षिप्त) स्पष्ट नहीं है, तो पहले मुझसे पूछें। सभी तथ्य वही रखें और बताएं कि क्या सुधारा गया।"
        ),
        PromptTemplate(
            id = "comm_summarize_thread",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.Outlined.Forum,
            titleEn = "Summarize a long thread",
            titleUr = "طویل گفتگو کا خلاصہ نکالیں",
            titleHi = "लंबी चैट या थ्रेड का सारांश दें",
            descEn = "Distill decisions, unresolved questions, and who owes what.",
            descUr = "فیصلے، باقی سوالات اور ذمہ داریاں واضح طور پر سامنے لائیں۔",
            descHi = "निर्णय, अनसुलझे प्रश्न और जिम्मेदारियां स्पष्ट रूप से दिखाएं।",
            promptEn = "Summarize a long email or chat thread for me. If the messages or key question I'm checking are missing, ask me first. List Decisions Made, Open Questions, Who Owes What, and Deadlines.",
            promptUr = "طویل ای میل یا چیٹ گفتگو کا خلاصہ نکالیں۔ اگر پیغامات یا مطلوبہ سوال واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ طے شدہ فیصلے، باقی سوالات، کس کے ذمے کیا ہے اور آخری تاریخیں الگ الگ لکھیں۔",
            promptHi = "एक लंबे ईमेल या चैट थ्रेड का सारांश बनाएं। यदि संदेश या मुख्य प्रश्न उपलब्ध नहीं है, तो पहले मुझसे पूछें। लिए गए निर्णय, शेष प्रश्न, किसकी क्या जिम्मेदारी है और समयसीमा अलग-अलग दिखाएं।"
        ),
        PromptTemplate(
            id = "comm_translate_message",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.Outlined.Translate,
            titleEn = "Translate a message naturally",
            titleUr = "پیغام کا فطری ترجمہ کریں",
            titleHi = "संदेश का स्वाभाविक अनुवाद करें",
            descEn = "Natural Urdu, Hindi, or English keeping names and nuance.",
            descUr = "نام، اعداد اور جذبات برقرار رکھتے ہوئے رواں ترجمہ۔",
            descHi = "नाम, संख्या और भाव सुरक्षित रखते हुए सहज अनुवाद।",
            promptEn = "Translate the message I paste naturally while preserving names, numbers, dates, and tone. If the target language (Urdu, Hindi, or English) or formality level is unclear, ask me first.",
            promptUr = "میرے دیے گئے پیغام کا فطری ترجمہ کریں جبکہ نام، اعداد، تاریخیں اور لہجہ محفوظ رہیں۔ اگر مطلوبہ زبان (اردو، ہندی یا انگریزی) یا رسمیت کی سطح واضح نہ ہو تو پہلے مجھ سے پوچھیں۔",
            promptHi = "मेरे दिए गए संदेश का नाम, संख्या, तारीखें और लहजा सुरक्षित रखते हुए स्वाभाविक अनुवाद करें। यदि लक्षित भाषा (हिंदी, उर्दू या अंग्रेज़ी) या औपचारिकता का स्तर स्पष्ट नहीं है, तो पहले मुझसे पूछें।"
        ),
        PromptTemplate(
            id = "comm_meeting_invite",
            category = TemplateCategory.COMMUNICATION,
            icon = Icons.Outlined.WorkOutline,
            titleEn = "Write a meeting invitation",
            titleUr = "میٹنگ کی دعوت کا پیغام لکھیں",
            titleHi = "मीटिंग आमंत्रण लिखें",
            descEn = "Clear agenda, duration, link placeholder, and prep notes.",
            descUr = "ایجنڈا، وقت، دورانیہ اور تیاری کے نکات کے ساتھ صاف دعوت نامہ۔",
            descHi = "एजेंडा, समय, अवधि और तैयारी के बिंदुओं सहित स्पष्ट निमंत्रण।",
            promptEn = "Draft a clear meeting invitation message. If the topic, date, time, duration, attendees, or location/link are unclear, ask me first. Include a short agenda and any prep items needed.",
            promptUr = "میٹنگ کا واضح دعوت نامہ تیار کریں۔ اگر موضوع، تاریخ، وقت، دورانیہ، شرکاء یا جگہ/لنک واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ مختصر ایجنڈا اور پیشگی تیاری کے نکات شامل کریں۔",
            promptHi = "एक स्पष्ट मीटिंग आमंत्रण ड्राफ्ट करें। यदि विषय, तारीख, समय, अवधि, प्रतिभागी या स्थान/लिंक स्पष्ट नहीं है, तो पहले मुझसे पूछें। संक्षिप्त एजेंडा और तैयारी के बिंदु शामिल करें।"
        ),

        // =========================================================================
        // 5. Schedule & Notes (9 templates)
        // =========================================================================
        PromptTemplate(
            id = "sched_upcoming_events",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.CalendarToday,
            titleEn = "Show me my upcoming events",
            titleUr = "آنے والے ایونٹس دکھائیں",
            titleHi = "मेरे आगामी इवेंट दिखाएं",
            descEn = "Chronological view highlighting what is next using current time.",
            descUr = "موجودہ وقت کے مطابق ترتیب وار ایونٹس اور اگلا پروگرام دکھائیں۔",
            descHi = "वर्तमान समय के अनुसार क्रमबद्ध इवेंट और अगला कार्यक्रम दिखाएं।",
            promptEn = "Show me my upcoming events. If it's unclear which calendar or date range to check, ask me first. List events in chronological order and keep any available details, such as start and end times and locations. Using my phone's current time, identify what's next.",
            promptUr = "میرے آنے والے ایونٹس دکھائیں۔ اگر یہ واضح نہ ہو کہ کون سا کیلنڈر یا تاریخوں کی حد دیکھنی ہے تو پہلے مجھ سے پوچھیں۔ ایونٹس کو وقت کی ترتیب سے دکھائیں اور دستیاب تفصیلات (شروع اور اختتام کا وقت، جگہ) برقرار رکھیں۔ فون کے موجودہ وقت کے لحاظ سے بتائیں کہ سب سے پہلے کیا ہے۔",
            promptHi = "मेरे आगामी इवेंट दिखाएं। यदि यह स्पष्ट नहीं है कि कौन सा कैलेंडर या तारीख की सीमा देखनी है, तो पहले मुझसे पूछें। इवेंट्स को समय के क्रम में सूचीबद्ध करें और उपलब्ध विवरण (शुरुआत/समाप्ति समय और स्थान) सुरक्षित रखें। फ़ोन के वर्तमान समय के आधार पर बताएं कि अगला इवेंट क्या है।"
        ),
        PromptTemplate(
            id = "sched_add_event",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.EventAvailable,
            titleEn = "Add an event to my calendar",
            titleUr = "کیلنڈر میں نیا ایونٹ شامل کریں",
            titleHi = "कैलेंडर में इवेंट जोड़ें",
            descEn = "Checks for conflicts before saving and never overwrites anything.",
            descUr = "محفوظ کرنے سے پہلے وقت کا تصادم جانچے اور تصدیق کے بغیر کچھ نہ بدلے۔",
            descHi = "सहेजने से पहले समय का टकराव जांचे और बिना पुष्टि कुछ न बदले।",
            promptEn = "Add the event I provide to my calendar. If the event details, date, start or end time, or target calendar are unclear, ask me first. Check for conflicts with existing events before saving. If there's a conflict, ask me to confirm before proceeding, and don't overwrite anything.",
            promptUr = "میرا دیا گیا ایونٹ کیلنڈر میں شامل کریں۔ اگر ایونٹ کی تفصیلات، تاریخ، شروع یا اختتام کا وقت یا مطلوبہ کیلنڈر واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ محفوظ کرنے سے پہلے موجودہ ایونٹس سے تصادم (conflict) چیک کریں۔ اگر تصادم ہو تو آگے بڑھنے سے پہلے تصدیق مانگیں اور کوئی پرانی چیز تبدیل نہ کریں۔",
            promptHi = "मेरे द्वारा दिया गया इवेंट कैलेंडर में जोड़ें। यदि इवेंट का विवरण, तारीख, शुरुआत या समाप्ति का समय या लक्षित कैलेंडर स्पष्ट नहीं है, तो पहले मुझसे पूछें। सहेजने से पहले मौजूदा इवेंट्स के साथ टकराव जांचें। यदि कोई टकराव हो, तो आगे बढ़ने से पहले मुझसे पुष्टि लें और कुछ भी ओवरराइट न करें।"
        ),
        PromptTemplate(
            id = "sched_daily_agenda",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.AutoMirrored.Outlined.ListAlt,
            titleEn = "Organize my day around priorities",
            titleUr = "آج کے دن کی ترجیحات ترتیب دیں",
            titleHi = "प्राथमिकताओं के अनुसार दिन व्यवस्थित करें",
            descEn = "Time-block top tasks with realistic buffers and rest breaks.",
            descUr = "اہم کاموں کے لیے وقفوں سمیت حقیقت پسندانہ ٹائم ٹیبل۔",
            descHi = "ज़रूरी कार्यों के लिए ब्रेक सहित व्यावहारिक समय-सारणी।",
            promptEn = "Help me plan today around my top priorities. If my task list, fixed meetings, energy peaks, or end-of-day cutoff are unclear, ask me first. Build a realistic schedule with buffer time between blocks.",
            promptUr = "میری اہم ترجیحات کے مطابق آج کا دن ترتیب دینے میں مدد کریں۔ اگر کاموں کی فہرست، مقررہ میٹنگز یا دن کے اختتام کا وقت واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ مناسب وقفوں کے ساتھ قابلِ عمل ٹائم ٹیبل بنائیں۔",
            promptHi = "मेरी मुख्य प्राथमिकताओं के अनुसार आज का दिन व्यवस्थित करने में मदद करें। यदि मेरी कार्य सूची, निश्चित मीटिंग या समाप्ति समय स्पष्ट नहीं है, तो पहले मुझसे पूछें। उचित ब्रेक सहित व्यावहारिक शेड्यूल बनाएं।"
        ),
        PromptTemplate(
            id = "sched_meeting_notes",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.EditNote,
            titleEn = "Turn notes into action items",
            titleUr = "میٹنگ نوٹس سے ایکشن آئٹمز نکالیں",
            titleHi = "नोट्स से एक्शन आइटम बनाएं",
            descEn = "Separate decisions, owners, deadlines, and open questions.",
            descUr = "فیصلے، ذمہ دار افراد، ڈیڈلائنز اور باقی سوالات الگ کریں۔",
            descHi = "निर्णय, जिम्मेदार व्यक्ति, समयसीमा और शेष प्रश्न अलग करें।",
            promptEn = "Organize my raw meeting notes into structured notes. If the notes, participants, or target format are unclear, ask me first. Separate Key Decisions, Action Items (with owner and due date if stated), and Open Questions.",
            promptUr = "میرے میٹنگ نوٹس کو منظم شکل دیں۔ اگر نوٹس، شرکاء یا مطلوبہ ترتیب واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ اہم فیصلے، کرنے کے کام (ذمہ دار اور تاریخ سمیت اگر دی گئی ہو) اور باقی سوالات الگ الگ لکھیں۔",
            promptHi = "मेरे मीटिंग नोट्स को व्यवस्थित रूप दें। यदि नोट्स, प्रतिभागी या अपेक्षित प्रारूप स्पष्ट नहीं है, तो पहले मुझसे पूछें। मुख्य निर्णय, कार्य बिंदु (ज़िम्मेदार व्यक्ति और तिथि सहित यदि दी गई हो) और शेष प्रश्न अलग-अलग लिखें।"
        ),
        PromptTemplate(
            id = "sched_set_reminder",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.Alarm,
            titleEn = "Set a smart reminder",
            titleUr = "سمارٹ ریمائنڈر سیٹ کریں",
            titleHi = "स्मार्ट रिमाइंडर सेट करें",
            descEn = "Clarify timing and repeat schedule before saving.",
            descUr = "وقت اور دہرانے کی ترتیب واضح کر کے یاد دہانی لگائیں۔",
            descHi = "सहेजने से पहले समय और दोहराव की पुष्टि करें।",
            promptEn = "Set up a reminder for me. If the reminder text, exact date/time, or whether it should repeat is unclear, ask me first. Confirm the final schedule before saving it.",
            promptUr = "میرے لیے ریمائنڈر سیٹ کریں۔ اگر یاد دہانی کی تحریر، درست تاریخ/وقت یا دہرانے کی ضرورت واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ محفوظ کرنے سے پہلے حتمی وقت کی تصدیق کریں۔",
            promptHi = "मेरे लिए रिमाइंडर सेट करें। यदि रिमाइंडर का विवरण, सटीक तारीख/समय या दोहराव स्पष्ट नहीं है, तो पहले मुझसे पूछें। सहेजने से पहले अंतिम समय की पुष्टि करें।"
        ),
        PromptTemplate(
            id = "sched_weekly_review",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.CalendarMonth,
            titleEn = "Review my week and plan ahead",
            titleUr = "ہفتہ وار جائزہ اور اگلا پلان",
            titleHi = "साप्ताहिक समीक्षा और अगली योजना",
            descEn = "Spot unfinished tasks, wins, and top 3 goals for next week.",
            descUr = "کامیابیاں، باقی کام اور اگلے ہفتے کے 3 اہم اہداف۔",
            descHi = "उपलब्धियां, अधूरे कार्य और अगले सप्ताह के 3 मुख्य लक्ष्य।",
            promptEn = "Guide my weekly review. If I haven't shared the date range, completed items, or unfinished tasks yet, ask me first. Summarize wins, carried-over items, bottlenecks, and propose 3 realistic priorities for next week.",
            promptUr = "میرے ہفتہ وار جائزے میں رہنمائی کریں۔ اگر میں نے تاریخوں کی حد، مکمل کام یا باقی کام نہ بتائے ہوں تو پہلے مجھ سے پوچھیں۔ کامیابیاں، ادھورے کام اور رکاوٹیں واضح کریں اور اگلے ہفتے کے لیے 3 عملی اہداف تجویز کریں۔",
            promptHi = "मेरी साप्ताहिक समीक्षा में मार्गदर्शन करें। यदि मैंने समय अवधि, पूर्ण कार्य या अधूरे कार्य साझा नहीं किए हैं, तो पहले मुझसे पूछें। उपलब्धियां, लंबित कार्य और बाधाएं संक्षेप में बताएं और अगले सप्ताह की 3 व्यावहारिक प्राथमिकताएं सुझाएं।"
        ),
        PromptTemplate(
            id = "sched_find_free_slot",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.Schedule,
            titleEn = "Find an open time slot",
            titleUr = "فارغ وقت کی گنجائش تلاش کریں",
            titleHi = "खाली समय स्लॉट खोजें",
            descEn = "Suggest meeting times that respect breaks and commute buffers.",
            descUr = "وقفوں اور سفر کے وقت کو بچا کر موزوں وقت تجویز کریں۔",
            descHi = "ब्रेक और आने-जाने के समय को ध्यान में रखते हुए उपयुक्त स्लॉट सुझाएं।",
            promptEn = "Find open time slots in my schedule for an upcoming task or meeting. If the date range, required duration, preferred hours, or calendar to check is unclear, ask me first. Respect existing events and include travel/break buffers.",
            promptUr = "میرے شیڈول میں نئے کام یا میٹنگ کے لیے فارغ وقت تلاش کریں۔ اگر تاریخوں کی حد، درکار دورانیہ، پسندیدہ اوقات یا کیلنڈر واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ موجودہ ایونٹس اور وقفوں کا خیال رکھیں۔",
            promptHi = "किसी कार्य या मीटिंग के लिए मेरे शेड्यूल में खाली समय खोजें। यदि तारीख की सीमा, अवधि, पसंदीदा समय या कैलेंडर स्पष्ट नहीं है, तो पहले मुझसे पूछें। मौजूदा इवेंट्स और ब्रेक बफ़र का ध्यान रखें।"
        ),
        PromptTemplate(
            id = "sched_quick_memo",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.Outlined.Mic,
            titleEn = "Structure a rough voice note",
            titleUr = "آواز کے نوٹ کو صاف ترتیب دیں",
            titleHi = "वॉइस नोट को व्यवस्थित करें",
            descEn = "Turn unstructured thoughts into a clean titled note and bullets.",
            descUr = "بکھرے ہوئے خیالات کو عنوان اور نکات میں منظم کریں۔",
            descHi = "बिखरे विचारों को शीर्षक और स्पष्ट बिंदुओं में बदलें।",
            promptEn = "Turn my rough memo or voice transcript into a clean note. If the note content or whether you want a summary vs. checklist is unclear, ask me first. Preserve exact names, numbers, and dates without inventing details.",
            promptUr = "میرے بکھرے ہوئے نوٹ یا آواز کی تحریر کو صاف منظم نوٹ میں بدلیں۔ اگر مواد یا مطلوبہ شکل (خلاصہ یا چیک لسٹ) واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ نام، اعداد اور تاریخیں بغیر تبدیلی کے محفوظ رکھیں۔",
            promptHi = "मेरे कच्चे नोट या वॉइस ट्रांसक्रिप्ट को साफ व्यवस्थित नोट में बदलें। यदि सामग्री या प्रारूप (सारांश या चेकलिस्ट) स्पष्ट नहीं है, तो पहले मुझसे पूछें। बिना कुछ जोड़े सटीक नाम, संख्या और तारीखें सुरक्षित रखें।"
        ),
        PromptTemplate(
            id = "sched_deadline_tracker",
            category = TemplateCategory.SCHEDULE_NOTES,
            icon = Icons.AutoMirrored.Outlined.FactCheck,
            titleEn = "List upcoming deadlines in order",
            titleUr = "آخری تاریخوں کی ترتیب وار فہرست",
            titleHi = "आगामी समयसीमाएं क्रम से दिखाएं",
            descEn = "Sort due dates and spot anything requiring early prep.",
            descUr = "قریب آنے والی ڈیڈلائنز اور پیشگی تیاری کی نشاندہی۔",
            descHi = "आसन्न समयसीमाओं और पूर्व तैयारी की पहचान।",
            promptEn = "List all my upcoming deadlines in chronological order. If the source list, category, or time window is unclear, ask me first. Highlight overdue items, due-this-week tasks, and items needing early preparation.",
            promptUr = "میری تمام آنے والی آخری تاریخوں کو ترتیب وار لکھیں۔ اگر فہرست، شعبہ یا وقت کی حد واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ گزر چکی تاریخیں، اس ہفتے کے کام اور پیشگی تیاری کے کام نمایاں کریں۔",
            promptHi = "मेरी सभी आगामी समयसीमाओं को कालानुक्रम में सूचीबद्ध करें। यदि स्रोत सूची, श्रेणी या समय अवधि स्पष्ट नहीं है, तो पहले मुझसे पूछें। विलंबित कार्य, इस सप्ताह के कार्य और पूर्व तैयारी वाले कार्य प्रमुखता से दिखाएं।"
        ),

        // =========================================================================
        // 6. Nutrition & Exercise (5 templates)
        // =========================================================================
        PromptTemplate(
            id = "health_workout_plan",
            category = TemplateCategory.NUTRITION_EXERCISE,
            icon = Icons.Outlined.FitnessCenter,
            titleEn = "Make me a workout plan",
            titleUr = "ورزش کا ہفتہ وار پلان بنائیں",
            titleHi = "मेरे लिए वर्कआउट प्लान बनाएं",
            descEn = "Plan workouts and rest fitting your goals, schedule, and condition.",
            descUr = "اہداف، دستیاب وقت اور جسمانی حالت کے مطابق ورزش اور آرام کا پلان۔",
            descHi = "लक्ष्य, समय और शारीरिक स्थिति के अनुसार व्यायाम और आराम की योजना।",
            promptEn = "Make me a one-week workout plan. If my fitness goals, current fitness level, available time, equipment, or physical limitations are unclear, ask me first. Use my recent exercise and recovery to plan each day's workout type, duration, intensity, and rest days.",
            promptUr = "میرے لیے ایک ہفتے کا ورزش پلان بنائیں۔ اگر میرے فٹنس اہداف، موجودہ فٹنس لیول، دستیاب وقت، آلات یا جسمانی پابندیاں واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ میری حالیہ ورزش اور بحالی کو مدنظر رکھتے ہوئے ہر دن کی ورزش کی قسم، دورانیہ، شدت اور آرام کے دن مقرر کریں۔",
            promptHi = "मेरे लिए एक सप्ताह का वर्कआउट प्लान बनाएं। यदि मेरे फिटनेस लक्ष्य, वर्तमान स्तर, उपलब्ध समय, उपकरण या शारीरिक सीमाएं स्पष्ट नहीं हैं, तो पहले मुझसे पूछें। मेरे हाल के व्यायाम और रिकवरी के आधार पर हर दिन के वर्कआउट का प्रकार, अवधि, तीव्रता और आराम के दिन तय करें।"
        ),
        PromptTemplate(
            id = "health_diet_balance",
            category = TemplateCategory.NUTRITION_EXERCISE,
            icon = Icons.Outlined.Restaurant,
            titleEn = "Check whether my diet is balanced",
            titleUr = "جانچیں کہ میری غذا متوازن ہے؟",
            titleHi = "जांचें कि मेरा आहार संतुलित है या नहीं",
            descEn = "Review protein, vegetables, water, and calories from your logs.",
            descUr = "پروٹین، سبزیاں، پانی اور کیلوریز کی بنیاد پر عملی تجاویز۔",
            descHi = "प्रोटीन, सब्ज़ियां, पानी और कैलोरी के आधार पर व्यावहारिक सुझाव।",
            promptEn = "Assess how balanced my diet is based on my existing food and water logs. If the period covered, portion sizes, or dietary goals are unclear, ask me first. Review my protein, vegetable, water, and total calorie intake, point out what I could adjust, and suggest practical next steps.",
            promptUr = "میری خوراک اور پانی کے ریکارڈ کی بنیاد پر جائزہ لیں کہ میری غذا کتنی متوازن ہے۔ اگر مدت، مقدار یا غذائی اہداف واضح نہ ہوں تو پہلے مجھ سے پوچھیں۔ پروٹین، سبزیوں، پانی اور کل کیلوریز کا جائزہ لیں، بہتری کے نکات بتائیں اور عملی اگلے قدم تجویز کریں۔",
            promptHi = "मेरे मौजूदा भोजन और पानी के लॉग के आधार पर आकलन करें कि मेरा आहार कितना संतुलित है। यदि अवधि, मात्रा या आहार लक्ष्य स्पष्ट नहीं हैं, तो पहले मुझसे पूछें। मेरे प्रोटीन, सब्ज़ी, पानी और कुल कैलोरी सेवन की समीक्षा करें, सुधार के बिंदु बताएं और व्यावहारिक अगले कदम सुझाएं।"
        ),
        PromptTemplate(
            id = "health_meal_prep",
            category = TemplateCategory.NUTRITION_EXERCISE,
            icon = Icons.Outlined.Restaurant,
            titleEn = "Plan simple balanced meals",
            titleUr = "سادہ متوازن کھانوں کا پلان",
            titleHi = "सरल संतुलित भोजन की योजना",
            descEn = "Everyday local meals matching dietary needs and cooking time.",
            descUr = "پسند، بجٹ اور دستیاب وقت کے مطابق گھریلو متوازن کھانے۔",
            descHi = "पसंद, बजट और समय के अनुसार घर के संतुलित भोजन।",
            promptEn = "Suggest a simple 3-day balanced meal plan. If my cuisine preference, allergies/restrictions, budget, or cooking time are unclear, ask me first. Include easy protein, vegetable, and hydration pairings using accessible everyday ingredients.",
            promptUr = "3 دن کے سادہ اور متوازن کھانوں کا پلان تجویز کریں۔ اگر پسندیدہ کھانے، الرجی یا پابندیاں، بجٹ یا پکانے کا وقت واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ عام دستیاب اجزاء سے پروٹین، سبزیوں اور پانی کا متوازن امتزاج بنائیں۔",
            promptHi = "3 दिन का सरल संतुलित भोजन प्लान सुझाएं। यदि भोजन प्राथमिकता, एलर्जी/प्रतिबंध, बजट या पकाने का समय स्पष्ट नहीं है, तो पहले मुझसे पूछें। आसानी से मिलने वाली सामग्री से प्रोटीन, सब्ज़ी और पानी के संतुलित विकल्प शामिल करें।"
        ),
        PromptTemplate(
            id = "health_hydration_check",
            category = TemplateCategory.NUTRITION_EXERCISE,
            icon = Icons.Outlined.WaterDrop,
            titleEn = "Review my daily water intake",
            titleUr = "روزانہ پانی پینے کا جائزہ",
            titleHi = "दैनिक पानी सेवन की समीक्षा",
            descEn = "Practical spacing reminders suited to climate and activity.",
            descUr = "موسم اور روزمرہ سرگرمی کے مطابق پانی کی تقسیم کے مشورے۔",
            descHi = "मौसम और गतिविधि के अनुसार पानी पीने का व्यावहारिक समय।",
            promptEn = "Review my daily hydration habit. If my typical daily intake, climate, activity level, or medical guidance is unclear, ask me first. Suggest realistic intervals to stay hydrated comfortably through the day.",
            promptUr = "میرے روزانہ پانی پینے کی عادت کا جائزہ لیں۔ اگر عام مقدار، موسم، جسمانی سرگرمی یا کوئی طبی ہدایت واضح نہ ہو تو پہلے مجھ سے پوچھیں۔ دن بھر آسانی سے پانی پینے کے عملی اوقات تجویز کریں۔",
            promptHi = "मेरी दैनिक पानी पीने की आदत की समीक्षा करें। यदि मेरी सामान्य मात्रा, मौसम, गतिविधि स्तर या चिकित्सीय सलाह स्पष्ट नहीं है, तो पहले मुझसे पूछें। दिन भर आराम से हाइड्रेटेड रहने के लिए व्यावहारिक अंतराल सुझाएं।"
        ),
        PromptTemplate(
            id = "health_stretch_break",
            category = TemplateCategory.NUTRITION_EXERCISE,
            icon = Icons.Outlined.AccessibilityNew,
            titleEn = "Design a desk stretch routine",
            titleUr = "کام کے دوران ہلکی ورزش کا معمول",
            titleHi = "डेस्क स्ट्रेच रूटीन बनाएं",
            descEn = "Gentle 5-minute mobility breaks for neck, shoulders, and back.",
            descUr = "گردن، کندھوں اور کمر کے لیے 5 منٹ کی ہلکی حرکتیں۔",
            descHi = "गर्दन, कंधों और पीठ के लिए 5 मिनट के हल्के स्ट्रेच।",
            promptEn = "Design a gentle 5-minute desk stretch routine. If I have any pain, injuries, mobility limits, or prefer seated-only moves, ask me first. Keep instructions safe, calm, and clear with breathing cues.",
            promptUr = "ڈیسک پر بیٹھ کر کام کرنے والوں کے لیے 5 منٹ کا ہلکا اسٹریچ روٹین بنائیں۔ اگر مجھے کسی قسم کا درد، چوٹ، محدود حرکت یا صرف بیٹھ کر کرنے کی ترجیح ہو تو پہلے مجھ سے پوچھیں۔ سانس لینے کی ہدایات کے ساتھ محفوظ اور آسان رہنمائی دیں۔",
            promptHi = "5 मिनट का हल्का डेस्क स्ट्रेच रूटीन तैयार करें। यदि मुझे कोई दर्द, चोट, सीमा या केवल बैठकर करने की प्राथमिकता है, तो पहले मुझसे पूछें। सांस लेने के संकेतों के साथ सुरक्षित और स्पष्ट निर्देश दें।"
        ),

        // =========================================================================
        // 7. Phone Management (3 templates)
        // =========================================================================
        PromptTemplate(
            id = "phone_status_check",
            category = TemplateCategory.PHONE_MANAGEMENT,
            icon = Icons.Outlined.Smartphone,
            titleEn = "Check my phone's status",
            titleUr = "فون کی موجودہ حالت جانچیں",
            titleHi = "मेरे फ़ोन की स्थिति जांचें",
            descEn = "Evidence-based review of battery, storage, network, and settings.",
            descUr = "بیٹری، اسٹوریج، نیٹ ورک اور سیٹنگز کا شواہد کے ساتھ جائزہ۔",
            descHi = "बैटरी, स्टोरेज, नेटवर्क और सेटिंग्स की प्रमाण-आधारित समीक्षा।",
            promptEn = "Check my phone's current status. Review the battery level, storage, network, and related settings to the extent you can access them. List anything that needs attention, the evidence for each finding, and suggested improvements. Rely only on verified readings from my device.",
            promptUr = "میرے فون کی موجودہ حالت چیک کریں۔ بیٹری لیول، اسٹوریج، نیٹ ورک اور متعلقہ سیٹنگز کا جہاں تک رسائی ہو جائزہ لیں۔ ہر توجہ طلب نکتہ، اس کا ثبوت اور بہتری کی تجویز لکھیں۔ صرف ڈیوائس سے حاصل شدہ مصدقہ معلومات پر انحصار کریں۔",
            promptHi = "मेरे फ़ोन की वर्तमान स्थिति जांचें। बैटरी स्तर, स्टोरेज, नेटवर्क और संबंधित सेटिंग्स की जहां तक पहुंच हो, समीक्षा करें। जो कुछ भी ध्यान मांगता है, उसके प्रमाण और सुधार के सुझाव सूचीबद्ध करें। केवल मेरे डिवाइस की सत्यापित रीडिंग पर निर्भर रहें।"
        ),
        PromptTemplate(
            id = "phone_dnd_on",
            category = TemplateCategory.PHONE_MANAGEMENT,
            icon = Icons.Outlined.DoNotDisturbOn,
            titleEn = "Turn on Do Not Disturb",
            titleUr = "ڈو ناٹ ڈسٹرب آن کریں",
            titleHi = "डू नॉट डिस्टर्ब चालू करें",
            descEn = "Uses existing call exceptions and never alters your list.",
            descUr = "موجودہ اہم کال استثنیٰ برقرار رکھتے ہوئے بغیر کسی تبدیلی کے فعال کریں۔",
            descHi = "मौजूदा महत्वपूर्ण कॉल अपवाद सुरक्षित रखते हुए चालू करें।",
            promptEn = "Turn on Do Not Disturb using my phone's existing exceptions for important calls. Don't add to or change the exception list. If you can't verify the existing settings, ask me first. Turn it on now without setting an end time, scheduling it to turn off later only if I ask.",
            promptUr = "فون کی موجودہ اہم کالز کے استثنیٰ (exceptions) کے ساتھ ڈو ناٹ ڈسٹرب آن کریں۔ اس فہرست میں کوئی اضافہ یا تبدیلی نہ کریں۔ اگر موجودہ سیٹنگز کی تصدیق نہ ہو سکے تو پہلے مجھ سے پوچھیں۔ ابھی بغیر اختتامی وقت کے آن کریں، اور بند کرنے کا شیڈول صرف میرے کہنے پر بنائیں۔",
            promptHi = "महत्वपूर्ण कॉलों के लिए मेरे फ़ोन के मौजूदा अपवादों के साथ डू नॉट डिस्टर्ब चालू करें। अपवाद सूची में कुछ भी जोड़ें या बदलें नहीं। यदि आप मौजूदा सेटिंग्स सत्यापित नहीं कर सकते, तो पहले मुझसे पूछें। इसे बिना समाप्ति समय के अभी चालू करें और मेरे कहने पर ही बाद में बंद करने का शेड्यूल बनाएं।"
        ),
        PromptTemplate(
            id = "phone_battery_tips",
            category = TemplateCategory.PHONE_MANAGEMENT,
            icon = Icons.Outlined.BatteryChargingFull,
            titleEn = "Find ways to save battery",
            titleUr = "بیٹری بچانے کے طریقے بتائیں",
            titleHi = "बैटरी बचाने के उपाय बताएं",
            descEn = "Check power drain factors and suggest safe tweaks first.",
            descUr = "بیٹری استعمال کی جانچ اور محفوظ اصلاحات کی تجاویز۔",
            descHi = "बैटरी खपत के कारणों और सुरक्षित सुधारों के सुझाव।",
            promptEn = "Review practical ways to extend my phone's battery life. Rely only on verified readings you can access; if battery stats, screen brightness, or background apps aren't readable, ask me first. Suggest safe adjustments and never force-stop critical services without my approval.",
            promptUr = "میرے فون کی بیٹری بچانے کے عملی طریقے تجویز کریں۔ صرف دستیاب مصدقہ معلومات استعمال کریں؛ اگر بیٹری کے اعدادوشمار، روشنی یا بیک گراؤنڈ ایپس نہ پڑھی جا سکیں تو پہلے مجھ سے پوچھیں۔ محفوظ تبدیلیاں تجویز کریں اور میری اجازت کے بغیر کوئی اہم سروس بند نہ کریں۔",
            promptHi = "मेरे फ़ोन की बैटरी लाइफ बढ़ाने के व्यावहारिक तरीके सुझाएं। केवल सत्यापित रीडिंग पर निर्भर रहें; यदि बैटरी आंकड़े, स्क्रीन ब्राइटनेस या बैकग्राउंड ऐप दिखाई नहीं देते, तो पहले मुझसे पूछें। सुरक्षित सुधार सुझाएं और मेरी अनुमति के बिना किसी महत्वपूर्ण सेवा को बंद न करें।"
        )
    )

    fun byCategory(category: TemplateCategory): List<PromptTemplate> =
        templates.filter { it.category == category }

    fun search(query: String, language: AppLanguage): List<PromptTemplate> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return templates
        return templates.filter { tpl ->
            tpl.titleEn.lowercase().contains(q) ||
                tpl.titleUr.lowercase().contains(q) ||
                tpl.titleHi.lowercase().contains(q) ||
                tpl.descEn.lowercase().contains(q) ||
                tpl.descUr.lowercase().contains(q) ||
                tpl.descHi.lowercase().contains(q) ||
                tpl.category.label(language).lowercase().contains(q) ||
                tpl.category.labelEn.lowercase().contains(q)
        }
    }
}
