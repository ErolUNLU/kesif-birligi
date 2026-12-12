package com.kesifbirligi;

import java.util.List;

public class AoTSurnames {
   public static final List<String> SURNAMES = List.of(
      "Ackerman",
      "Arlert",
      "Azumabito",
      "Blouse",
      "Braun",
      "Dok",
      "Finger",
      "Forster",
      "Fritz",
      "Galliard",
      "Grice",
      "Hoover",
      "Kirstein",
      "Kruger",
      "Ksaver",
      "Leonhart",
      "Lenz",
      "Pixis",
      "Ral",
      "Reiss",
      "Sadies",
      "Smith",
      "Springer",
      "Tybur",
      "Yeager",
      "Zacharias"
   );
   public static final List<String> NAME_SUGGESTIONS = List.of(
      "Klaus", "Viktor", "Lukas", "Erich", "Cedric", "Tobias", "Ronald", "Kurt", "Wilhelm", "Conrad", "Felix", "Maxim"
   );

   public static boolean isValidSurname(String surname) {
      if (surname == null) {
         return false;
      } else {
         for (String s : SURNAMES) {
            if (s.equalsIgnoreCase(surname)) {
               return true;
            }
         }

         return false;
      }
   }

   public static String getExactSurname(String surname) {
      if (surname == null) {
         return "Yeager";
      } else {
         for (String s : SURNAMES) {
            if (s.equalsIgnoreCase(surname)) {
               return s;
            }
         }

         return "Yeager";
      }
   }

   public static String getClanDescription(String surname) {
      if (surname == null) {
         return "Vatandaş soyu";
      } else {
         String var1 = surname.toLowerCase();

         return switch (var1) {
            case "ackerman" -> "Titan avcısı savaşçı soyu";
            case "fritz", "reiss" -> "Eldia'nın kadim kraliyet soyu";
            case "tybur" -> "Savaş Çekici Titanı soylu hanedanı";
            case "yeager" -> "Saldırı ve Kurucu Titan soyu";
            case "arlert" -> "Devasa Titan stratejist soyu";
            case "braun" -> "Zırhlı Titan savaşçı soyu";
            case "leonhart" -> "Dişi Titan dövüşçü soyu";
            case "galliard", "grice" -> "Çene Titanı çevik soyu";
            case "finger" -> "Araba Titanı dayanıklı soyu";
            case "smith" -> "Keşif Birliği komutan soyu";
            case "zoe" -> "Askeri araştırma soyu";
            case "azumabito" -> "Hizuru doğu klanı soyluları";
            case "pixis" -> "Garnizon savunma önderleri";
            case "dok" -> "Askeri İnzibat önderleri";
            case "zacharias" -> "Seçkin iz sürücü soyu";
            case "blouse" -> "Dauper orman avcısı soyu";
            case "kirstein" -> "Trost bölgesi önder soyu";
            case "springer" -> "Ragako köyü gözcü soyu";
            case "forster" -> "Yeagerci sadık soy";
            default -> "Paradis Adası vatandaş ailesi";
         };
      }
   }

   public static List<String> forcedChoices(Bloodline blood) {
      if (blood == Bloodline.ROYAL) return List.of("Reiss", "Tybur", "Azumabito");
      if (blood == Bloodline.ACKERMAN) return List.of("Ackerman");
      return List.of();
   }

   public static boolean isFounder(String account) {
      return "Charlotteere".equalsIgnoreCase(account);
   }

   public static boolean canSelect(String s, String account, Bloodline blood) {
      if (!isValidSurname(s)) return false;
      if (s.equalsIgnoreCase("Fritz")) return isFounder(account);
      if (s.equalsIgnoreCase("Ackerman")) return blood == Bloodline.ACKERMAN;
      if (blood == Bloodline.ACKERMAN) return false;
      boolean royal = s.equalsIgnoreCase("Reiss") || s.equalsIgnoreCase("Tybur") || s.equalsIgnoreCase("Azumabito");
      return royal == (blood == Bloodline.ROYAL);
   }

   public static String lockReason(String s, Bloodline blood) {
      if (s.equals("Fritz")) return "§6\ud83d\udd12 Sadece Kurucu";
      if (s.equals("Ackerman")) return "§c\ud83d\udd12 Sadece Ackerman kanı seçebilir";
      if (blood == Bloodline.ACKERMAN) return "§c\ud83d\udd12 Ackermanlar Ackerman soyuna bağlıdır";
      if (blood == Bloodline.ROYAL) return "§c\ud83d\udd12 Kraliyet: Reiss, Tybur veya Azumabito";
      return "§c\ud83d\udd12 Sadece Kraliyet seçebilir";
   }

   public static float cmToScale(int cm) {
      return Math.max(160, Math.min(200, cm)) / 180.0F;
   }

   public static String imperial(int cm) {
      int total = (int)Math.round(cm / 2.54);
      return total / 12 + "'" + total % 12 + "\"";
   }
}
