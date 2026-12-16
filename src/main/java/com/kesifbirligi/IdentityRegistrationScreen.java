package com.kesifbirligi;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.util.UUID;

public class IdentityRegistrationScreen extends Screen {
   private static final int GUI_WIDTH = 480;
   private static final int GUI_HEIGHT = 275;
   public final boolean readOnly;
   private int left;
   private int top;
   private EditBox firstNameField;
   private String selectedSurname = "Yeager";
   private int heightCm = 180;
   private boolean isDraggingSlider = false;
   private int surnamePage = 0;
   private static final int SURNAMES_PER_PAGE = 9;
   private int sliderX;
   private int sliderY;
   private static final int SLIDER_WIDTH = 210;
   private static final int SLIDER_HEIGHT = 12;
   private String hoveredTooltip = null;

   public IdentityRegistrationScreen() {
      this(false);
   }

   private final UUID subjectId;

   private UUID subject() {
      return this.subjectId != null ? this.subjectId : this.minecraft.player.getUUID();
   }

   private ResourceLocation skin() {
      var info = this.minecraft.getConnection() == null ? null : this.minecraft.getConnection().getPlayerInfo(this.subject());
      return info != null ? info.getSkinLocation() : this.minecraft.player.getSkinTextureLocation();
   }

   public IdentityRegistrationScreen(boolean readOnly) {
      this(readOnly, null);
   }

   public IdentityRegistrationScreen(boolean readOnly, UUID subjectId) {
      super(Component.literal(readOnly ? "Paradis Vatandaş Kimlik Dosyası" : "Paradis Vatandaş Kayıt Defteri"));
      this.readOnly = readOnly;
      this.subjectId = subjectId;
   }

   protected void init() {
      super.init();
      this.left = (this.width - 480) / 2;
      this.top = (this.height - 275) / 2;
      this.firstNameField = new EditBox(this.font, this.left + 14, this.top + 50, 210, 18, Component.literal("İsim"));
      this.firstNameField.setMaxLength(16);
      this.firstNameField.setHint(Component.literal("İsmini yaz (örn. Klaus)..."));
      this.addRenderableWidget(this.firstNameField);
      this.sliderX = this.left + 14;
      this.sliderY = this.top + 186;
      if (this.readOnly) {
         String lFirst = Net.own(this.subject()).first();
         this.firstNameField.setValue(lFirst.isEmpty() ? "???" : lFirst);
         this.firstNameField.setEditable(false);
         this.selectedSurname = Net.own(this.subject()).surname();
         this.heightCm = Net.own(this.subject()).height();
      } else {
         String accountName = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getGameProfile().getName() : "";
         Bloodline bloodline = Net.ownBlood(this.subject());
         if (bloodline == Bloodline.ACKERMAN) {
            this.selectedSurname = "Ackerman";
         } else if (bloodline == Bloodline.ROYAL) {
            this.selectedSurname = AoTSurnames.isFounder(accountName) ? "Fritz" : "Reiss";
         } else if (AoTSurnames.isFounder(accountName)) {
            this.selectedSurname = "Fritz";
         } else {
            this.selectedSurname = "Yeager";
         }

      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      this.hoveredTooltip = null;
      String accountName = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getGameProfile().getName() : "";
      Bloodline bloodline = Net.ownBlood(this.subject());
      context.fill(this.left, this.top, this.left + 480, this.top + 275, -183560173);
      context.renderOutline(this.left, this.top, 480, 275, -13710223);
      context.renderOutline(this.left + 1, this.top + 1, 478, 273, -2839539);
      String title = this.readOnly ? "§2⚔ §6§lPARADİS VATANDAŞ KİMLİK DOSYASI §r§2⚔" : "§2⚔ §6§lPARADİS VATANDAŞ KAYIT DEFTERİ §r§2⚔";
      int tw = this.font.width(title);
      context.drawString(this.font, title, this.left + (480 - tw) / 2, this.top + 10, 16777215, true);
      if (this.readOnly) {
         // Ense sayacı
         String napes = "§c⚔ §7Kesilen ense: §f" + NapeStats.CLIENT.getOrDefault(this.subject(), 0);
         context.drawString(this.font, napes, this.left + 480 - 14 - this.font.width(napes), this.top + 39, 16777215, true);
      }
      String sub = this.readOnly
         ? "§7Resmi vatandaş kaydı - Mühürlü, sadece okunur."
         : "§7Paradis Duvarları için adını, soyunu ve boyunu bildir.";
      int sw = this.font.width(sub);
      context.drawString(this.font, sub, this.left + (480 - sw) / 2, this.top + 22, 12436423, true);
      context.drawString(this.font, "§61. §fİsim:", this.left + 14, this.top + 39, 16777215, true);
      String rawFirst = this.firstNameField.getValue().trim();
      boolean isFirstTaken = !this.readOnly && Net.isTaken(rawFirst, this.subject());
      boolean isValidLen = rawFirst.length() >= 2;
      String nameStatus;
      if (this.readOnly) {
         nameStatus = "§2✔ İsim kaydedildi ve mühürlendi";
      } else if (rawFirst.isEmpty()) {
         nameStatus = "§7Öneriler: §eKlaus, Viktor, Lukas";
      } else if (!isValidLen) {
         nameStatus = "§7[En az 2 harf olmalı]";
      } else if (isFirstTaken) {
         nameStatus = "§c✖ Bu isim alınmış!";
      } else {
         nameStatus = "§a✔ Bu isim kullanılabilir";
      }

      context.drawString(this.font, nameStatus, this.left + 14, this.top + 71, 16777215, false);
      String clanHeader = "§62. §fSoyadı: §e" + this.selectedSurname;
      if (this.readOnly) {
         clanHeader = clanHeader + " §7(§2● Mühürlü Soy§7)";
      } else if (bloodline == Bloodline.ACKERMAN) {
         clanHeader = clanHeader + " §7(§c⚡ Ackerman Kanı§7)";
      } else if (bloodline == Bloodline.ROYAL) {
         clanHeader = clanHeader + " §7(§6\ud83d\udc51 Kraliyet Kanı§7)";
      }

      context.drawString(this.font, clanHeader, this.left + 14, this.top + 86, 16777215, true);
      int maxPages = (int)Math.ceil((double)AoTSurnames.SURNAMES.size() / 9.0);
      int startIndex = this.surnamePage * 9;
      int endIndex = Math.min(startIndex + 9, AoTSurnames.SURNAMES.size());
      int gridStartX = this.left + 14;
      int gridStartY = this.top + 98;
      int btnW = 68;
      int btnH = 14;

      for (int i = startIndex; i < endIndex; i++) {
         int slot = i - startIndex;
         int col = slot % 3;
         int row = slot / 3;
         int bx = gridStartX + col * 71;
         int by = gridStartY + row * 16;
         String sName = AoTSurnames.SURNAMES.get(i);
         boolean isSelected = sName.equalsIgnoreCase(this.selectedSurname);
         boolean isAllowed = !this.readOnly && AoTSurnames.canSelect(sName, accountName, bloodline);
         String lockReason = this.readOnly
            ? (isSelected ? null : "§7\ud83d\udd12 Dosya mühürlü (sadece okunur)")
            : (isAllowed ? null : AoTSurnames.lockReason(sName, bloodline));
         this.renderClanButton(context, bx, by, btnW, btnH, sName, isSelected, isAllowed || isSelected, lockReason, mouseX, mouseY);
      }

      int columnCenterX = this.left + 14 + 105;
      boolean prevHover = mouseX >= this.left + 18 && mouseX <= this.left + 64 && mouseY >= this.top + 146 && mouseY <= this.top + 160;
      boolean nextHover = mouseX >= this.left + 174 && mouseX <= this.left + 220 && mouseY >= this.top + 146 && mouseY <= this.top + 160;
      context.drawString(this.font, prevHover ? "§e[< Geri]" : "§7[< Geri]", this.left + 20, this.top + 150, 16777215, false);
      String pageInfo = "§8Sayfa " + (this.surnamePage + 1) + "/" + maxPages;
      int piWidth = this.font.width(pageInfo);
      context.drawString(this.font, pageInfo, columnCenterX - piWidth / 2, this.top + 150, 8947848, false);
      context.drawString(this.font, nextHover ? "§e[İleri >]" : "§7[İleri >]", this.left + 176, this.top + 150, 16777215, false);
      String imperial = AoTSurnames.imperial(this.heightCm);
      context.drawString(
         this.font, "§63. §fBoy: §a" + this.heightCm + " cm §7(" + imperial + ")", this.left + 14, this.top + 170, 16777215, true
      );
      context.fill(this.sliderX, this.sliderY, this.sliderX + 210, this.sliderY + 12, -16247794);
      context.renderOutline(this.sliderX, this.sliderY, 210, 12, -13710223);
      float progress = (float)(this.heightCm - 160) / 40.0F;
      int fillW = (int)(progress * 210.0F);
      context.fill(this.sliderX + 1, this.sliderY + 1, this.sliderX + fillW, this.sliderY + 12 - 1, -1607545743);
      int thumbX = this.sliderX + fillW - 3;
      context.fill(thumbX, this.sliderY - 2, thumbX + 6, this.sliderY + 12 + 2, -932849);
      context.renderOutline(thumbX, this.sliderY - 2, 6, 16, -1);
      context.drawString(this.font, "§8160 cm", this.sliderX, this.sliderY + 16, 8947848, false);
      context.drawString(this.font, "§8180 cm", this.sliderX + 105 - 14, this.sliderY + 16, 8947848, false);
      context.drawString(this.font, "§8200 cm", this.sliderX + 210 - 30, this.sliderY + 16, 8947848, false);
      this.renderDossierCard(context, this.left + 238, this.top + 38, mouseX, mouseY);
      int submitY = this.top + 242;
      int submitW = 452;
      int submitH = 22;
      boolean isHoverSubmit = mouseX >= this.left + 14 && mouseX <= this.left + 14 + submitW && mouseY >= submitY && mouseY <= submitY + submitH;
      if (this.readOnly) {
         int btnBg = isHoverSubmit ? -266843608 : -267374566;
         int btnBorder = isHoverSubmit ? -932849 : -13710223;
         context.fill(this.left + 14, submitY, this.left + 14 + submitW, submitY + submitH, btnBg);
         context.renderOutline(this.left + 14, submitY, submitW, submitH, btnBorder);
         String submitLabel = "§2✔ RESMİ VATANDAŞ KAYDI §7[Kapatmak için tıkla]";
         int subW = this.font.width(submitLabel);
         context.drawString(this.font, submitLabel, this.left + 14 + (submitW - subW) / 2, submitY + 7, 16777215, true);
      } else {
         boolean canSubmit = isValidLen && !isFirstTaken && AoTSurnames.canSelect(this.selectedSurname, accountName, bloodline);
         int btnBg = canSubmit ? (isHoverSubmit ? -266843608 : -267374566) : -267249131;
         int btnBorder = canSubmit ? (isHoverSubmit ? -932849 : -13710223) : -13413052;
         context.fill(this.left + 14, submitY, this.left + 14 + submitW, submitY + submitH, btnBg);
         context.renderOutline(this.left + 14, submitY, submitW, submitH, btnBorder);
         String submitLabel;
         if (isFirstTaken) {
            submitLabel = "§c✖ BU İSİM BAŞKA BİR VATANDAŞTA";
         } else if (!isValidLen) {
            submitLabel = "§7[İsim için en az 2 harf yaz]";
         } else if (!AoTSurnames.canSelect(this.selectedSurname, accountName, bloodline)) {
            submitLabel = "§c✖ BU SOYADI KANINA UYGUN DEĞİL";
         } else {
            submitLabel = "§a§l✔ KİMLİĞİ ONAYLA VE PARADİS'E KATIL";
         }

         int subW = this.font.width(submitLabel);
         context.drawString(this.font, submitLabel, this.left + 14 + (submitW - subW) / 2, submitY + 7, 16777215, true);
      }

      if (this.hoveredTooltip != null) {
         int tipW = this.font.width(this.hoveredTooltip) + 8;
         int tipX = Math.min(mouseX + 8, this.width - tipW - 4);
         int tipY = mouseY - 14;
         context.fill(tipX, tipY, tipX + tipW, tipY + 12, -267907573);
         context.renderOutline(tipX, tipY, tipW, 12, -932849);
         context.drawString(this.font, this.hoveredTooltip, tipX + 4, tipY + 2, 16777215, false);
      }

      super.render(context, mouseX, mouseY, delta);
   }

   private void renderClanButton(
      GuiGraphics context, int x, int y, int w, int h, String name, boolean isSelected, boolean isAllowed, String lockReason, int mouseX, int mouseY
   ) {
      boolean isHovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
      if (isHovered && lockReason != null) {
         this.hoveredTooltip = lockReason;
      }

      int bg;
      int border;
      String text;
      if (isSelected) {
         bg = -266714070;
         border = -13710223;
         text = "§a§l" + name;
      } else if (!isAllowed) {
         bg = -267908343;
         border = isHovered ? -6741470 : -14540254;
         text = "§8\ud83d\udd12 " + name;
      } else {
         bg = isHovered ? -267113954 : -267774448;
         border = isHovered ? -932849 : -14987982;
         text = isHovered ? "§e" + name : "§f" + name;
      }

      context.fill(x, y, x + w, y + h, bg);
      context.renderOutline(x, y, w, h, border);
      int tw = this.font.width(text);
      context.drawString(this.font, text, x + (w - tw) / 2, y + 3, 16777215, true);
   }

   private void renderDossierCard(GuiGraphics context, int cardX, int cardY, int mouseX, int mouseY) {
      int cardW = 228;
      int cardH = 192;
      context.fill(cardX, cardY, cardX + cardW, cardY + cardH, -670559731);
      context.renderOutline(cardX, cardY, cardW, cardH, -2839539);
      context.renderOutline(cardX + 1, cardY + 1, cardW - 2, cardH - 2, -15443406);
      String cardTitle = "§6§lASKERİ KİMLİK";
      int ctw = this.font.width(cardTitle);
      context.drawString(this.font, cardTitle, cardX + (cardW - ctw) / 2, cardY + 7, 16777215, true);
      String cardSub = "§8Rose Duvarı Nüfus Kaydı §7- §2● Geçerli";
      int csw = this.font.width(cardSub);
      context.drawString(this.font, cardSub, cardX + (cardW - csw) / 2, cardY + 18, 12436423, true);
      context.fill(cardX + 8, cardY + 29, cardX + cardW - 8, cardY + 30, -14003651);
      int headX = cardX + 10;
      int headY = cardY + 35;
      int headSize = 34;
      context.fill(headX - 1, headY - 1, headX + headSize + 1, headY + headSize + 1, -16777216);
      context.renderOutline(headX - 1, headY - 1, headSize + 2, headSize + 2, -13710223);
      if (this.minecraft != null && this.minecraft.player != null) {
         PlayerFaceRenderer.draw(context, this.skin(), headX, headY, headSize);
      }

      String rawFirst = this.firstNameField.getValue().trim();
      String displayFirst = rawFirst.isEmpty() ? "???" : rawFirst.substring(0, 1).toUpperCase() + (rawFirst.length() > 1 ? rawFirst.substring(1) : "");
      String fullName = displayFirst + " " + this.selectedSurname;
      context.drawString(this.font, "§7Ad: §e§l" + fullName, cardX + 50, cardY + 37, 16777215, true);
      context.drawString(this.font, "§7Köken: §fParadis Adası", cardX + 50, cardY + 49, 11184810, false);
      context.drawString(this.font, "§7Yıl: §8845 Kaydı", cardX + 50, cardY + 60, 8947848, false);
      int detailY = cardY + 76;
      context.drawString(this.font, "§7▸ Soyadı:", cardX + 10, detailY, 11184810, false);
      context.drawString(this.font, "  §a§l" + this.selectedSurname, cardX + 10, detailY + 11, 16777215, true);
      String clanDesc = AoTSurnames.getClanDescription(this.selectedSurname);
      context.drawString(this.font, "  §8" + clanDesc, cardX + 10, detailY + 22, 8947848, false);
      detailY += 36;
      String imperial = AoTSurnames.imperial(this.heightCm);
      float scaleVal = AoTSurnames.cmToScale(this.heightCm);
      context.drawString(this.font, "§7▸ Boy:", cardX + 10, detailY, 11184810, false);
      context.drawString(
         this.font,
         "  §f§l" + this.heightCm + " cm §7(" + imperial + ") §8- §e" + String.format("%.3fx", scaleVal),
         cardX + 10,
         detailY + 11,
         16777215,
         true
      );
      detailY += 26;
      context.drawString(this.font, "§7▸ Durum: §2§lParadis Vatandaşı", cardX + 10, detailY, 16777215, true);
      context.drawString(this.font, "§8[Resmi Ordu Mührü]", cardX + 10, detailY + 12, 6710886, false);
   }

   private void updateSliderFromMouse(double mouseX) {
      if (!this.readOnly) {
         double clampedX = Mth.clamp(mouseX, (double)this.sliderX, (double)(this.sliderX + 210));
         double progress = (clampedX - (double)this.sliderX) / 210.0;
         int newHeight = (int)Math.round(160.0 + progress * 40.0);
         this.heightCm = Mth.clamp(newHeight, 160, 200);
      }
   }

   private void submitEnlistment() {
      if (this.readOnly) {
         this.onClose();
      } else {
         String rawFirst = this.firstNameField.getValue().trim();
         String accountName = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getGameProfile().getName() : "";
         Bloodline bloodline = Net.ownBlood(this.subject());
         if (rawFirst.length() >= 2 && !Net.isTaken(rawFirst, this.subject())) {
            if (AoTSurnames.canSelect(this.selectedSurname, accountName, bloodline)) {
               Net.CHANNEL.sendToServer(new Net.Submit(rawFirst, this.selectedSurname, this.heightCm));

               if (this.minecraft != null && this.minecraft.player != null) {
                  this.minecraft.player.playSound(SoundEvents.PLAYER_LEVELUP, 0.35F, 1.0F);
               }

               this.onClose();
            }
         }
      }
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0) {
         if (!this.readOnly) {
            if (mouseX >= (double)(this.sliderX - 4)
               && mouseX <= (double)(this.sliderX + 210 + 4)
               && mouseY >= (double)(this.sliderY - 4)
               && mouseY <= (double)(this.sliderY + 12 + 4)) {
               this.isDraggingSlider = true;
               this.updateSliderFromMouse(mouseX);
               return true;
            }

            String accountName = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getGameProfile().getName() : "";
            Bloodline bloodline = Net.ownBlood(this.subject());
            int maxPages = (int)Math.ceil((double)AoTSurnames.SURNAMES.size() / 9.0);
            int startIndex = this.surnamePage * 9;
            int endIndex = Math.min(startIndex + 9, AoTSurnames.SURNAMES.size());
            int gridStartX = this.left + 14;
            int gridStartY = this.top + 98;
            int btnW = 68;
            int btnH = 14;

            for (int i = startIndex; i < endIndex; i++) {
               int slot = i - startIndex;
               int col = slot % 3;
               int row = slot / 3;
               int bx = gridStartX + col * 71;
               int by = gridStartY + row * 16;
               if (mouseX >= (double)bx && mouseX <= (double)(bx + btnW) && mouseY >= (double)by && mouseY <= (double)(by + btnH)) {
                  String sName = AoTSurnames.SURNAMES.get(i);
                  if (AoTSurnames.canSelect(sName, accountName, bloodline)) {
                     this.selectedSurname = sName;
                     if (this.minecraft != null && this.minecraft.player != null) {
                        this.minecraft.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4F, 1.2F);
                     }
                  } else if (this.minecraft != null && this.minecraft.player != null) {
                     this.minecraft.player.playSound(SoundEvents.VILLAGER_NO, 0.6F, 0.6F);
                  }

                  return true;
               }
            }
         }

         int maxPages = (int)Math.ceil((double)AoTSurnames.SURNAMES.size() / 9.0);
         if (mouseX >= (double)(this.left + 18)
            && mouseX <= (double)(this.left + 64)
            && mouseY >= (double)(this.top + 146)
            && mouseY <= (double)(this.top + 160)) {
            if (this.surnamePage > 0) {
               this.surnamePage--;
               if (this.minecraft != null && this.minecraft.player != null) {
                  this.minecraft.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4F, 1.0F);
               }
            }

            return true;
         }

         if (mouseX >= (double)(this.left + 174)
            && mouseX <= (double)(this.left + 220)
            && mouseY >= (double)(this.top + 146)
            && mouseY <= (double)(this.top + 160)) {
            if (this.surnamePage < maxPages - 1) {
               this.surnamePage++;
               if (this.minecraft != null && this.minecraft.player != null) {
                  this.minecraft.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4F, 1.2F);
               }
            }

            return true;
         }

         int submitY = this.top + 242;
         int submitW = 452;
         int submitH = 22;
         if (mouseX >= (double)(this.left + 14)
            && mouseX <= (double)(this.left + 14 + submitW)
            && mouseY >= (double)submitY
            && mouseY <= (double)(submitY + submitH)) {
            this.submitEnlistment();
            return true;
         }
      }

      return super.mouseClicked(mouseX, mouseY, button);
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (button == 0) {
         this.isDraggingSlider = false;
      }

      return super.mouseReleased(mouseX, mouseY, button);
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      if (this.isDraggingSlider && !this.readOnly) {
         this.updateSliderFromMouse(mouseX);
         return true;
      } else {
         return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
      }
   }

   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (keyCode == 257 || keyCode == 335) {
         this.submitEnlistment();
         return true;
      } else if (keyCode == 256) {
         this.onClose();
         return true;
      } else {
         return super.keyPressed(keyCode, scanCode, modifiers);
      }
   }
}
