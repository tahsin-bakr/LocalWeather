/*
 * Local Weather - Android weather and prayer times app
 * Copyright (C) 2026 Tahsin Bakr
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.tahsinbakr.weather;

/** Countries (the capital is used as the place). {english name, capital, lat, lon, arabic name (search only)} */
public class Countries {
    public static final String[][] LIST = {
        {"Egypt", "Cairo", "30.0444", "31.2357", "مصر"},
        {"Saudi Arabia", "Riyadh", "24.7136", "46.6753", "السعودية"},
        {"United Arab Emirates", "Abu Dhabi", "24.4539", "54.3773", "الإمارات"},
        {"Qatar", "Doha", "25.2854", "51.5310", "قطر"},
        {"Kuwait", "Kuwait City", "29.3759", "47.9774", "الكويت"},
        {"Bahrain", "Manama", "26.2285", "50.5860", "البحرين"},
        {"Oman", "Muscat", "23.5880", "58.3829", "عُمان"},
        {"Yemen", "Sana'a", "15.3694", "44.1910", "اليمن"},
        {"Iraq", "Baghdad", "33.3152", "44.3661", "العراق"},
        {"Syria", "Damascus", "33.5138", "36.2765", "سوريا"},
        {"Lebanon", "Beirut", "33.8938", "35.5018", "لبنان"},
        {"Jordan", "Amman", "31.9454", "35.9284", "الأردن"},
        {"Palestine", "Jerusalem", "31.7683", "35.2137", "فلسطين"},
        {"Libya", "Tripoli", "32.8872", "13.1913", "ليبيا"},
        {"Tunisia", "Tunis", "36.8065", "10.1815", "تونس"},
        {"Algeria", "Algiers", "36.7538", "3.0588", "الجزائر"},
        {"Morocco", "Rabat", "34.0209", "-6.8416", "المغرب"},
        {"Sudan", "Khartoum", "15.5007", "32.5599", "السودان"},
        {"Mauritania", "Nouakchott", "18.0735", "-15.9582", "موريتانيا"},
        {"Somalia", "Mogadishu", "2.0469", "45.3182", "الصومال"},
        {"Djibouti", "Djibouti", "11.5721", "43.1456", "جيبوتي"},
        {"Ethiopia", "Addis Ababa", "9.0300", "38.7400", "إثيوبيا"},
        {"Kenya", "Nairobi", "-1.2921", "36.8219", "كينيا"},
        {"Nigeria", "Abuja", "9.0765", "7.3986", "نيجيريا"},
        {"South Africa", "Pretoria", "-25.7479", "28.2293", "جنوب أفريقيا"},
        {"Turkey", "Ankara", "39.9334", "32.8597", "تركيا"},
        {"Iran", "Tehran", "35.6892", "51.3890", "إيران"},
        {"Pakistan", "Islamabad", "33.6844", "73.0479", "باكستان"},
        {"India", "New Delhi", "28.6139", "77.2090", "الهند"},
        {"Bangladesh", "Dhaka", "23.8103", "90.4125", "بنغلاديش"},
        {"Afghanistan", "Kabul", "34.5553", "69.2075", "أفغانستان"},
        {"China", "Beijing", "39.9042", "116.4074", "الصين"},
        {"Japan", "Tokyo", "35.6762", "139.6503", "اليابان"},
        {"South Korea", "Seoul", "37.5665", "126.9780", "كوريا الجنوبية"},
        {"Indonesia", "Jakarta", "-6.2088", "106.8456", "إندونيسيا"},
        {"Malaysia", "Kuala Lumpur", "3.1390", "101.6869", "ماليزيا"},
        {"Singapore", "Singapore", "1.3521", "103.8198", "سنغافورة"},
        {"Thailand", "Bangkok", "13.7563", "100.5018", "تايلاند"},
        {"Philippines", "Manila", "14.5995", "120.9842", "الفلبين"},
        {"Australia", "Canberra", "-35.2809", "149.1300", "أستراليا"},
        {"New Zealand", "Wellington", "-41.2866", "174.7756", "نيوزيلندا"},
        {"Russia", "Moscow", "55.7558", "37.6173", "روسيا"},
        {"Ukraine", "Kyiv", "50.4501", "30.5234", "أوكرانيا"},
        {"Poland", "Warsaw", "52.2297", "21.0122", "بولندا"},
        {"Germany", "Berlin", "52.5200", "13.4050", "ألمانيا"},
        {"France", "Paris", "48.8566", "2.3522", "فرنسا"},
        {"United Kingdom", "London", "51.5074", "-0.1278", "بريطانيا"},
        {"Ireland", "Dublin", "53.3498", "-6.2603", "إيرلندا"},
        {"Spain", "Madrid", "40.4168", "-3.7038", "إسبانيا"},
        {"Portugal", "Lisbon", "38.7223", "-9.1393", "البرتغال"},
        {"Italy", "Rome", "41.9028", "12.4964", "إيطاليا"},
        {"Greece", "Athens", "37.9838", "23.7275", "اليونان"},
        {"Netherlands", "Amsterdam", "52.3676", "4.9041", "هولندا"},
        {"Belgium", "Brussels", "50.8503", "4.3517", "بلجيكا"},
        {"Switzerland", "Bern", "46.9480", "7.4474", "سويسرا"},
        {"Austria", "Vienna", "48.2082", "16.3738", "النمسا"},
        {"Sweden", "Stockholm", "59.3293", "18.0686", "السويد"},
        {"Norway", "Oslo", "59.9139", "10.7522", "النرويج"},
        {"Denmark", "Copenhagen", "55.6761", "12.5683", "الدنمارك"},
        {"Finland", "Helsinki", "60.1699", "24.9384", "فنلندا"},
        {"Cyprus", "Nicosia", "35.1856", "33.3823", "قبرص"},
        {"United States", "Washington, D.C.", "38.9072", "-77.0369", "الولايات المتحدة"},
        {"Canada", "Ottawa", "45.4215", "-75.6972", "كندا"},
        {"Mexico", "Mexico City", "19.4326", "-99.1332", "المكسيك"},
        {"Brazil", "Brasilia", "-15.7939", "-47.8828", "البرازيل"},
        {"Argentina", "Buenos Aires", "-34.6037", "-58.3816", "الأرجنتين"},
        {"Chile", "Santiago", "-33.4489", "-70.6693", "تشيلي"},
        {"Colombia", "Bogota", "4.7110", "-74.0721", "كولومبيا"},
        {"Peru", "Lima", "-12.0464", "-77.0428", "بيرو"},
        {"Cuba", "Havana", "23.1136", "-82.3666", "كوبا"},
    };

    /** The list sorted A to Z by English name (the app is English; the Arabic name is only used for search). */
    public static final String[][] SORTED = sorted();
    private static String[][] sorted() {
        String[][] a = LIST.clone();
        final java.text.Collator col = java.text.Collator.getInstance(java.util.Locale.ENGLISH);
        java.util.Arrays.sort(a, new java.util.Comparator<String[]>() { public int compare(String[] x, String[] y) { return col.compare(x[0], y[0]); } });
        return a;
    }
}
