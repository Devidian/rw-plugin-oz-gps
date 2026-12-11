package de.omegazirkel.risingworld.gps.ui;

import de.omegazirkel.risingworld.tools.ui.AssetManager;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.style.Align;
import net.risingworld.api.ui.style.DisplayStyle;
import net.risingworld.api.ui.style.Justify;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.ScaleMode;
import net.risingworld.api.ui.style.Unit;

public class MarkerIconButton extends OZUIElement {


    public MarkerIconButton(Player player, String iconKey) {
        super();
        this.setClickable(true);
        this.setBorder(1);
        this.setHoverBackgroundColor(GPSTheme.color("gps.cardHover", 0x611F1AF2));
        this.setBackgroundColor(GPSTheme.color("gps.card", 0x23211EEA));
        this.setBorderColor(GPSTheme.color("gps.cardBorder", 0xF2BF3F42));
        this.setBorderEdgeRadius(6, false);
        this.setPivot(Pivot.UpperLeft);
        this.style.display.set(DisplayStyle.Flex);
        this.style.justifyContent.set(Justify.Center);
        this.style.alignItems.set(Align.Center);
        this.style.width.set(80, Unit.Pixel);
        this.style.height.set(80, Unit.Pixel);
        int margin = 2;
        this.style.marginBottom.set(margin, Unit.Pixel);
        this.style.marginTop.set(margin, Unit.Pixel);
        this.style.marginLeft.set(margin, Unit.Pixel);
        this.style.marginRight.set(margin, Unit.Pixel);
        this.style.backgroundImage.set(AssetManager.getIcon(player, iconKey));
        this.style.backgroundImageScaleMode.set(ScaleMode.ScaleToFit);
    }

    public void setSelected(Boolean selected) {
        if (selected) {
            this.setBackgroundColor(GPSTheme.color("gps.selectedCard", 0x301907EA));
            this.setBorderColor(GPSTheme.color("gps.selectedCardBorder", 0xFF7A1EDB));
        } else {
            this.setBackgroundColor(GPSTheme.color("gps.card", 0x23211EEA));
            this.setBorderColor(GPSTheme.color("gps.cardBorder", 0xF2BF3F42));
        }
    }

}
