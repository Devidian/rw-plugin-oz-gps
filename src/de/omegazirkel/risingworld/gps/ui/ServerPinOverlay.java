package de.omegazirkel.risingworld.gps.ui;

import de.omegazirkel.risingworld.GPS;
import de.omegazirkel.risingworld.gps.PluginGUI;
import de.omegazirkel.risingworld.gps.ServerPin;
import de.omegazirkel.risingworld.gps.ServerPinAddress;
import de.omegazirkel.risingworld.tools.I18n;
import de.omegazirkel.risingworld.tools.ui.AdvancedButton;
import de.omegazirkel.risingworld.tools.ui.AdvancedButtonFactory;
import de.omegazirkel.risingworld.tools.ui.OZUIElement;
import net.risingworld.api.callbacks.Callback;
import net.risingworld.api.objects.Player;
import net.risingworld.api.ui.UIElement;
import net.risingworld.api.ui.UILabel;
import net.risingworld.api.ui.UITextField;
import net.risingworld.api.ui.style.Align;
import net.risingworld.api.ui.style.DisplayStyle;
import net.risingworld.api.ui.style.FlexDirection;
import net.risingworld.api.ui.style.Font;
import net.risingworld.api.ui.style.Justify;
import net.risingworld.api.ui.style.Pivot;
import net.risingworld.api.ui.style.TextAnchor;
import net.risingworld.api.ui.style.Unit;

/** Admin-only editor for a server pin. It intentionally shares the flex action footer with marker dialogs. */
public class ServerPinOverlay extends OZUIElement {

    private final ServerPin existingPin;
    private final Callback<ServerPin> onSaved;
    private final SelectMarkerIconPanel iconSelection;
    private UITextField nameInput;
    private UITextField addressInput;
    private UITextField passwordInput;

    private static I18n t() { return I18n.getInstance(GPS.name); }

    public ServerPinOverlay(Player player, ServerPin existingPin, Callback<ServerPin> onSaved) {
        this.existingPin = existingPin;
        this.onSaved = onSaved;
        setClickable(false);
        setPivot(Pivot.UpperLeft);
        setSize(100, 100, true);
        setBackgroundColor(GPSTheme.color("gps.backdrop", 0x00000066));
        iconSelection = new SelectMarkerIconPanel(player, existingPin == null ? "marker-server-1" : existingPin.getIcon(), PluginGUI.serverPinKeys);
        addChild(iconSelection);
        addChild(detailsPanel(player));
        addChild(actionsPanel(player));
    }

    private UIElement detailsPanel(Player player) {
        OZUIElement panel = new OZUIElement();
        panel.setSize(24, 31, true);
        panel.setPivot(Pivot.UpperCenter);
        panel.setPosition(68, 22, true);
        panel.setBackgroundColor(GPSTheme.color("gps.panel", 0x000000DB));
        panel.setBorderColor(GPSTheme.color("gps.panelBorder", 0xF2BF3F99));
        panel.setBorder(1);
        panel.setBorderEdgeRadius(6, false);
        panel.style.paddingBottom.set(5); panel.style.paddingTop.set(5); panel.style.paddingLeft.set(5); panel.style.paddingRight.set(5);
        addField(panel, player, "tc.label.server.pin.name", existingPin == null ? "" : existingPin.getName(), 7, input -> nameInput = input);
        addField(panel, player, "tc.label.server.pin.address", existingPin == null ? "" : existingPin.getAddress(), 37, input -> addressInput = input);
        addField(panel, player, "tc.label.server.pin.password", existingPin == null ? "" : existingPin.getPassword(), 67, input -> passwordInput = input);
        return panel;
    }

    private void addField(UIElement panel, Player player, String labelKey, String value, int top, Callback<UITextField> result) {
        UILabel label = new UILabel(t().get(labelKey, player));
        label.setFontColor(GPSTheme.color("gps.text", 0xFFFFFFFF));
        label.setSize(90, 12, true); label.setFontSize(15); label.setFont(Font.DefaultBold);
        label.setTextAlign(TextAnchor.MiddleLeft); label.setPivot(Pivot.UpperLeft); label.setPosition(5, top, true);
        panel.addChild(label);
        UITextField input = new UITextField(value);
        input.setSize(90, 20, true); input.setReadOnly(false); input.setPivot(Pivot.UpperLeft); input.setPosition(5, top + 10, true);
        input.setBackgroundColor(GPSTheme.color("gps.input", 0x050505C6)); input.setBorder(1); input.setBorderColor(GPSTheme.color("gps.inputBorder", 0xF2BF3F75)); input.setBorderEdgeRadius(4, false);
        panel.addChild(input); result.onCall(input);
    }

    private UIElement actionsPanel(Player player) {
        OZUIElement panel = new OZUIElement();
        panel.setSize(24, 7, true); panel.setPivot(Pivot.UpperCenter); panel.setPosition(68, 55, true);
        panel.setBackgroundColor(GPSTheme.color("gps.panel", 0x000000DB)); panel.setBorderColor(GPSTheme.color("gps.panelBorder", 0xF2BF3F99)); panel.setBorder(1); panel.setBorderEdgeRadius(6, false);
        panel.style.display.set(DisplayStyle.Flex); panel.style.flexDirection.set(FlexDirection.Row); panel.style.justifyContent.set(Justify.Center); panel.style.alignItems.set(Align.Center);
        panel.addChild(actionButton(AdvancedButtonFactory.ok(t().get("tc.btn.save", player), event -> save(player))));
        panel.addChild(actionButton(AdvancedButtonFactory.cancel(t().get("tc.btn.cancel", player), event -> close(event.getPlayer()))));
        return panel;
    }

    private UIElement actionButton(AdvancedButton button) {
        button.setPivot(Pivot.UpperLeft);
        button.style.display.set(DisplayStyle.Flex); button.style.justifyContent.set(Justify.Center); button.style.alignItems.set(Align.Center);
        button.style.width.set(42, Unit.Percent); button.style.height.set(36, Unit.Pixel); button.style.marginLeft.set(2, Unit.Pixel); button.style.marginRight.set(2, Unit.Pixel); button.setBorderEdgeRadius(4, false);
        return button;
    }

    private void save(Player player) {
        nameInput.getCurrentText(player, name -> addressInput.getCurrentText(player, address -> passwordInput.getCurrentText(player, password -> {
            String icon = iconSelection.getSelectedKey();
            if (name == null || name.isBlank() || icon == null) { player.sendTextMessage(t().get("tc.gps.server.pin.invalid", player)); return; }
            if (!ServerPinAddress.isValid(address)) { player.sendTextMessage(t().get("tc.gps.server.pin.address.invalid", player)); return; }
            ServerPin pin = existingPin == null ? new ServerPin(player.getDbID(), name.trim(), icon, address.trim(), password) : existingPin;
            if (existingPin != null) { pin.setName(name.trim()); pin.setIcon(icon); pin.setAddress(address.trim()); pin.setPassword(password); }
            closeAfterSave(player);
            onSaved.onCall(pin);
        })));
    }

    /** Keeps the parent GridView alive so its active Warp Marker tab can resume after saving. */
    private void closeAfterSave(Player player) {
        player.removeUIElement(this);
        player.deleteAttribute("gps-ui-overlay");
    }

    public void close(Player player) { player.removeUIElement(this); player.deleteAttribute("gps-ui-overlay"); player.closeAllActiveUIWindows(); }
}
