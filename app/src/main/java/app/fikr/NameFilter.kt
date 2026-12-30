package app.fikr

private fun norm(s: String) = s.replace(Regex("[\\u064B-\\u065F\\u0670\\u0640\\u200B-\\u200F]"), "")
    .replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي').replace('ة', 'ه').lowercase()

private val divine = norm("الله إله رب رحمن رحيم ملك قدوس سلام مؤمن مهيمن عزيز جبار متكبر خالق بارئ مصور غفار قهار وهاب رزاق فتاح عليم قابض باسط خافض رافع معز مذل سميع بصير حكم عدل لطيف خبير حليم عظيم غفور شكور علي كبير حفيظ مقيت حسيب جليل كريم رقيب مجيب واسع حكيم ودود مجيد باعث شهيد حق وكيل قوي متين ولي حميد محصي مبدئ معيد محيي مميت حي قيوم واجد ماجد واحد أحد صمد قادر مقتدر مقدم مؤخر أول آخر ظاهر باطن والي متعالي بر تواب منتقم عفو رؤوف مقسط جامع غني مغني مانع ضار نافع نور هادي بديع باقي وارث رشيد صبور")
    .split(" ").toSet()

fun isDivine(input: String): Boolean {
    val s = norm(input)
    val flat = s.filter { it.isLetter() }
    return listOf("الله", "لله", "allah", "god").any { it in flat } ||
        s.split(Regex("[^\\p{L}]+")).any { it in divine || it.removePrefix("ال") in divine }
}
