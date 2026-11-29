package io.github.sudabake.appliedagristics.client;
import appeng.util.Icon;
import appeng.client.gui.style.Blitter;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;

import io.github.sudabake.appliedagristics.registry.StackTags;

import io.github.sudabake.appliedagristics.block.*;
import io.github.sudabake.appliedagristics.menu.MachineMenu;
import io.github.sudabake.appliedagristics.network.Messages;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class MachineScreen extends appeng.client.gui.AEBaseScreen<MachineMenu> {
  private final List<appeng.client.gui.widgets.AECheckbox> checks = new ArrayList<>();
  private final List<EditBox> targets = new ArrayList<>();
  private final List<Button> applies = new ArrayList<>();
  private boolean draggingScroll;
  private appeng.client.gui.widgets.AECheckbox cropFilter;
  private appeng.client.gui.widgets.AECheckbox autoNewSeeds;
  private Button buildArray;
  private String rowSignature = "";
  private final appeng.client.gui.widgets.IconButton recoveryWarning;

  public MachineScreen(MachineMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title, appeng.client.gui.style.StyleManager.loadStyleDoc(menu.machine instanceof EarlyPlanter ? "/screens/appliedagristics_early.json" : "/screens/appliedagristics_planter.json"));
    recoveryWarning = addToLeftToolbar(new appeng.client.gui.widgets.IconButton(button -> {}) {
      @Override protected appeng.util.Icon getIcon() { return Icon.INVALID; }
      @Override public List<Component> getTooltipMessage() {
        return List.of(Component.translatable("gui.appliedagristics.inventory_unresolved", menu.state.getIntOr("unresolved", 0)));
      }
    });
    inventoryLabelX = menu.machine instanceof EarlyPlanter ? 8 : 79;
    inventoryLabelY = menu.machine instanceof EarlyPlanter ? 126 : 150;
  }

  @Override
  protected boolean shouldAddToolbar() {
    return !(menu.machine instanceof EarlyPlanter);
  }

  private void send(int action, String id, long value) {
    ClientPacketDistributor.sendToServer(
        new Messages.Control(menu.machine.getBlockPos(), menu.containerId, menu.sessionToken, action, id, value, ItemStack.EMPTY));
  }

  @Override
  protected void init() {
    super.init();
    checks.clear();
    targets.clear();
    applies.clear();
    rowSignature = "";
    if (!menu.machine.networkMachine()) return;
    if (menu.machine instanceof NetworkPlanter) {
      buildArray = addRenderableWidget(Button.builder(
                  Component.translatable("gui.appliedagristics.build_array"), b -> send(18, "", 0))
              .bounds(leftPos+109,topPos+26,112,18).build(AeButton::new));
      autoNewSeeds = addRenderableWidget(new appeng.client.gui.widgets.AECheckbox(
          leftPos + 136, topPos + 6, 94, 16, style,
          Component.translatable("gui.appliedagristics.auto_new_seeds")));
      autoNewSeeds.setChangeListener(() -> send(14, "", 0));
      cropFilter = addRenderableWidget(new appeng.client.gui.widgets.AECheckbox(
          leftPos + 232, topPos + 6, 80, 16, style,
          Component.translatable("gui.appliedagristics.hide_vanilla")));
      cropFilter.setChangeListener(() -> send(12, "", 0));
      addRenderableWidget(
          Button.builder(
                  Component.translatable("gui.appliedagristics.enable_all"), b -> send(5, "", 0))
              .bounds(leftPos + 232, topPos + 26, 38, 18)
              .build(AeButton::new));
      addRenderableWidget(
          Button.builder(
                  Component.translatable("gui.appliedagristics.disable_all"), b -> send(6, "", 0))
              .bounds(leftPos + 273, topPos + 26, 39, 18)
              .build(AeButton::new));
    }
    for (int i = 0; i < 4; i++) {
      final int index = i;
      int y = topPos + rowY(i);
      var check = addRenderableWidget(new appeng.client.gui.widgets.AECheckbox(
          leftPos + 8, y + 2, 22, 16, style, Component.empty()));
      check.setChangeListener(() -> {
        var row = row(index);
        if (row != null) send(row.getBooleanOr("enabled", false) ? 2 : 1,
            row.getStringOr("id", ""), target(index, row));
      });
      checks.add(check);
      if (menu.machine instanceof NetworkPlanter) {
        var target =
            addRenderableWidget(
                new EditBox(
                    font,
                    leftPos + 196,
                    y,
                    64,
                    18,
                    Component.translatable("gui.appliedagristics.target")));
        target.setMaxLength(19);
        target.setFilter(s -> s.matches("[0-9]*|-1|-"));
        targets.add(target);
        applies.add(
            addRenderableWidget(
                Button.builder(
                        Component.literal("✓"),
                        b -> {
                          var row = row(index);
                          if (row != null)
                            send(
                                row.getBooleanOr("enabled", false) ? 1 : 2,
                                row.getStringOr("id", ""),
                                target(index, row));
                        })
                    .bounds(leftPos + 263, y, 20, 18)
                    .build(AeButton::new)));
      }
    }
  }

  private int rowY(int index) {
    return 60 + index * 22;
  }

  private CompoundTag row(int index) {
    var rows = menu.state.getListOrEmpty("rows");
    return index < rows.size() ? rows.getCompound(index).orElse(null) : null;
  }

  private long target(int index, CompoundTag row) {
    try {
      return Long.parseLong(targets.get(index).getValue());
    } catch (NumberFormatException e) {
      return row.getLongOr("target", 0L);
    }
  }

  @Override
  public void containerTick() {
    super.containerTick();
    if (menu.machine.networkMachine())
      menu.page = Math.clamp(menu.page, 0, Math.max(0, menu.state.getIntOr("pages", 0) - 1));
    if (cropFilter != null) cropFilter.setSelected(menu.state.getBooleanOr("hideOrdinary", false));
    if (autoNewSeeds != null) autoNewSeeds.setSelected(menu.state.getBooleanOr("autoEnableNewSeeds", false));
    var signature = new StringBuilder();
    for (int i = 0; i < checks.size(); i++) {
      var row = row(i);
      if (row != null) signature.append(row.getStringOr("id", "")).append(';');
    }
    boolean changed = !signature.toString().equals(rowSignature);
    rowSignature = signature.toString();
    for (int i = 0; i < checks.size(); i++) {
      var row = row(i);
      checks.get(i).visible = row != null;
      if (row != null) checks.get(i).setSelected(row.getBooleanOr("enabled", false));
      if (i < targets.size()) {
        var box = targets.get(i);
        box.visible = row != null;
        applies.get(i).visible = row != null;
        if (row != null && (changed || !box.isFocused()))
          box.setValue(Long.toString(row.getLongOr("target", 0L)));
      }
    }
  }

  @Override
  public void drawBG(GuiGraphicsExtractor g, int offsetX, int offsetY, int mouseX, int mouseY, float partialTick) {
    if (menu.machine instanceof EarlyPlanter) {
      g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF181818);
      g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFF0F0F0);
      g.fill(leftPos + 4, topPos + 4, leftPos + imageWidth - 4, topPos + imageHeight - 4, 0xFFC6C6C6);
    } else super.drawBG(g, offsetX, offsetY, mouseX, mouseY, partialTick);
    for (var slot : menu.slots) {
      int x = leftPos + slot.x - 1, y = topPos + slot.y - 1;
      if (menu.machine instanceof EarlyPlanter) {
        g.fill(x, y, x + 18, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFF1F1F5);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
      } else Blitter.icon(Icon.SLOT_BACKGROUND).dest(x, y).blit(g);
    }
    if (menu.machine instanceof EarlyPlanter) {
      drawWaterTank(g, leftPos + 7, topPos + 26, 16, 60);
      label(g, "seed", 26, 26);
      label(g, "farmland", 62, 26);
      label(g, "output", 108, 20);
      g.text(
          font,
          Component.translatable("gui.appliedagristics.water", menu.state.getIntOr("water", 0)),
          leftPos + 12,
          topPos + 96,
          0xFF404054,
          false);
      progress(g, 12, 112, 152);
    } else {
      if (menu.machine instanceof NetworkPlanter)
        g.text(
            font,
            font.plainSubstrByWidth(
                "×"
                    + compact(menu.state.getDoubleOr("speed", 0.0))
                    + "  "
                    + compact(menu.state.getDoubleOr("power", 0.0))
                    + " AE/t",
                buildArray!=null && buildArray.visible ? 91 : 212),
            leftPos + 16,
            topPos + 31,
            0xFF404054,
            false);
      label(g, menu.machine instanceof NetworkPlanter ? "seed_parallel" : "seed_count", 54, 48);
      if (menu.machine instanceof NetworkPlanter) {
        label(g, "stock", 145, 48);
        label(g, "target", 196, 48);
        label(g, "state", 288, 48);
      }
      for (int i = 0; i < checks.size(); i++) {
        var row = row(i);
        if (row == null) continue;
        int y = topPos + rowY(i);
        int x = leftPos + 32;
        g.fill(x, y - 1, leftPos + 310, y + 21, 0xFFBFC0CE);
        var seed =
            StackTags.read(minecraft.level.registryAccess(), row.getCompoundOrEmpty("seed"));
        g.item(seed, x + 2, y);
        var crop =
            com.blakebr0.mysticalagriculture.registry.CropRegistry.getInstance()
                .getCropById(
                    net.minecraft.resources.Identifier.tryParse(row.getStringOr("id", "")));
        String name =
            io.github.sudabake.appliedagristics.biology.BioData.seed(seed)
                ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                    .getValue(io.github.sudabake.appliedagristics.biology.BioData.identity(seed))
                    .getDescription()
                    .getString()
                : crop == null
                    ? seed.getHoverName().getString()
                    : crop.getDisplayName().getString();
        boolean hover = mouseX >= x && mouseX < x + 96 && mouseY >= y && mouseY < y + 22;
        rowText(g, name, x + 22, y + 1, 70, 0xFF404054, false);
        rowText(
            g,
            row.getLongOr("used", 0L) + "/" + row.getLongOr("count", 0L),
            x + 22,
            y + 11,
            70,
            0xFF66667A,
            hover);
        if (menu.machine instanceof NetworkPlanter) {
          var output =
              StackTags.read(minecraft.level.registryAccess(), row.getCompoundOrEmpty("output"));
          g.item(output, leftPos + 126, y);
          g.text(
              font,
              font.plainSubstrByWidth(Long.toString(row.getLongOr("stock", 0L)), 48),
              leftPos + 145,
              y + 4,
              0xFF404054,
              false);
          g.text(
              font,
              font.plainSubstrByWidth(
                  Component.translatable("status.appliedagristics." + row.getStringOr("status", ""))
                      .getString(),
                  28),
              leftPos + 288,
              y + 4,
              0xFF404054,
              false);
        }
      }
      int positions = Math.max(1, menu.state.getIntOr("pages", 0));
      if (positions > 1) {
        g.fill(leftPos + 313, topPos + 60, leftPos + 316, topPos + 146, 0xFF88899E);
        int thumbY = topPos + 60 + (int) (70L * menu.page / (positions - 1));
        g.fill(leftPos + 313, thumbY, leftPos + 316, thumbY + 16, 0xFF7476AC);
      }
    }
  }

  private void rowText(
      GuiGraphicsExtractor g, String value, int x, int y, int width, int color, boolean scroll) {
    if (scroll && font.width(value) > width)
      g.textRenderer().acceptScrolling(Component.literal(value).withColor(color & 0xFFFFFF), x, y, x + width, y + 9, y);
    else g.text(font, font.plainSubstrByWidth(value, width), x, y, color, false);
  }

  private void drawWaterTank(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
    WaterGauge.draw(graphics, x, y, width, height, menu.state.getIntOr("water", 0));
  }

  private static final class AeButton extends appeng.client.gui.widgets.AE2Button {
    private AeButton(Button.Builder builder) {
      this(builder.build());
    }

    private AeButton(Button button) {
      super(
          button.getX(),
          button.getY(),
          button.getWidth(),
          button.getHeight(),
          button.getMessage(),
          b -> button.onPress(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0)));
    }
  }

  private void label(GuiGraphicsExtractor g, String key, int x, int y) {
    g.text(
        font,
        Component.translatable("gui.appliedagristics." + key),
        leftPos + x,
        topPos + y,
        0xFF404054,
        false);
  }

  private void progress(GuiGraphicsExtractor g, int x, int y, int width) {
    g.fill(
        leftPos + x,
        topPos + y,
        leftPos + x + width,
        topPos + y + 8,
        menu.machine instanceof EarlyPlanter ? 0xFF8B8B8B : 0xFF88899E);
    int filled =
        (int)
            Math.min(
                width,
                (long) menu.state.getIntOr("progress", 0)
                    * width
                    / Math.max(1, menu.state.getIntOr("duration", 0)));
    g.fill(
        leftPos + x,
        topPos + y,
        leftPos + x + filled,
        topPos + y + 8,
        menu.machine instanceof EarlyPlanter ? 0xFF699548 : 0xFF7476AC);
  }

  @Override
  public void drawFG(GuiGraphicsExtractor g, int offsetX, int offsetY, int mouseX, int mouseY) {
    super.drawFG(g, offsetX, offsetY, mouseX, mouseY);
    var status =
        Component.translatable("status.appliedagristics." + menu.state.getStringOr("status", ""));
    int x = menu.machine instanceof EarlyPlanter ? 30 : 8;
    int y = menu.machine instanceof EarlyPlanter ? 78 : 150;
    int width = menu.machine instanceof EarlyPlanter ? 70 : 65;
    g.text(font, font.plainSubstrByWidth(status.getString(), width), x, y, 0xFF404054, false);
  }

  @Override
  protected void updateBeforeRender() {
    super.updateBeforeRender();
    if (buildArray!=null) buildArray.visible=menu.state.contains("formed") && !menu.state.getBooleanOr("formed", false);
    recoveryWarning.setVisibility(menu.state.getIntOr("unresolved", 0) > 0);
  }

  @Override
  public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
    super.extractRenderState(g, mouseX, mouseY, partialTick);
    if (menu.machine instanceof NetworkPlanter && mouseY >= topPos + 26 && mouseY <= topPos + 46) {
      if (mouseX >= leftPos + 16 && mouseX < leftPos + 236)
        g.setComponentTooltipForNextFrame(
            font,
            List.of(
                Component.translatable(
                    "gui.appliedagristics.module_summary",
                    menu.state.getIntOr("speedModules", 0),
                    menu.state.getIntOr("parallelModules", 0),
                    menu.state.getBooleanOr("conversion", false) ? "✓" : "×"),
                Component.translatable(
                    "gui.appliedagristics.network_speed",
                    String.format(Locale.ROOT, "%.3f", menu.state.getDoubleOr("speed", 0.0))),
                Component.translatable(
                    "gui.appliedagristics.network_power", compact(menu.state.getDoubleOr("power", 0.0)))),
            mouseX,
            mouseY);
    }
    if (menu.machine instanceof EarlyPlanter
        && mouseX >= leftPos + 8
        && mouseX < leftPos + 168
        && mouseY >= topPos + 94
        && mouseY < topPos + 122) {
      var tips = new ArrayList<Component>();
      tips.add(Component.translatable("gui.appliedagristics.harvest_rules"));
      tips.add(
          Component.translatable(
              "gui.appliedagristics.cycle_help",
              menu.state.getIntOr("baseTicks", 0) / 20,
              menu.state.getIntOr("waterTicks", 0) / 20));
      if (!menu.state.getStringOr("crux", "").isEmpty())
        tips.add(
            Component.translatable("gui.appliedagristics.crux_help", menu.state.getStringOr("crux", "")));
      if (menu.state.getBooleanOr("mystical", false)) {
        tips.add(
            Component.translatable(
                "gui.appliedagristics.seed_chance",
                String.format(Locale.ROOT, "%.1f", menu.state.getDoubleOr("seedChance", 0.0))));
        tips.add(
            Component.translatable(
                "gui.appliedagristics.fertilizer_chance",
                String.format(Locale.ROOT, "%.1f", menu.state.getDoubleOr("fertilizerChance", 0.0))));
      }
      g.setComponentTooltipForNextFrame(font, tips, mouseX, mouseY);
    }
    for (int i = 0; i < checks.size(); i++) {
      var row = row(i);
      if (row == null) continue;
      int y = topPos + rowY(i);
      if (mouseY >= y && mouseY < y + 20) {

        if (menu.machine instanceof NetworkPlanter
            && mouseX >= leftPos + 196
            && mouseX < leftPos + 260)
          g.setTooltipForNextFrame(
              font, Component.translatable("gui.appliedagristics.target_help"), mouseX, mouseY);
        if (mouseX >= leftPos + 34 && mouseX < leftPos + 50)
          g.setTooltipForNextFrame(
              font,
              StackTags.read(minecraft.level.registryAccess(), row.getCompoundOrEmpty("seed")),
              mouseX,
              mouseY);
        else if (menu.machine instanceof NetworkPlanter && mouseX >= leftPos + 126 && mouseX < leftPos + 142)
          g.setTooltipForNextFrame(font, StackTags.read(minecraft.level.registryAccess(), row.getCompoundOrEmpty("output")), mouseX, mouseY);
        else if (menu.machine instanceof NetworkPlanter
            && mouseX >= leftPos + 145
            && mouseX < leftPos + 192)
          g.setTooltipForNextFrame(
              font, Component.literal(Long.toString(row.getLongOr("stock", 0L))), mouseX, mouseY);
        else if (menu.machine instanceof NetworkPlanter
            && mouseX >= leftPos + 288
            && mouseX < leftPos + 318)
          g.setTooltipForNextFrame(
              font,
              Component.translatable("status.appliedagristics." + row.getStringOr("status", "")),
              mouseX,
              mouseY);
        else if (menu.machine instanceof NetworkPlanter
            && mouseX >= leftPos + 54
            && mouseX < leftPos + 124)
          g.setComponentTooltipForNextFrame(
              font,
              List.of(
                  Component.literal(row.getLongOr("used", 0L) + " / " + row.getLongOr("count", 0L)),
                  Component.translatable(
                      "gui.appliedagristics.network_power", compact(row.getDoubleOr("power", 0.0))),
                  Component.translatable(
                      "gui.appliedagristics.required_power",
                      compact(row.getDoubleOr("requiredPower", 0.0))),
                  Component.translatable(
                      "gui.appliedagristics.full_load_power",
                      compact(row.getDoubleOr("fullLoadPower", 0.0))),
                  Component.translatable(
                      "gui.appliedagristics.next_speed_power",
                      compact(row.getDoubleOr("nextSpeedPower", 0.0))),
                  Component.translatable(
                      "gui.appliedagristics.next_parallel_power",
                      compact(row.getDoubleOr("nextParallelPower", 0.0)))),
              mouseX,
              mouseY);
      }
    }
  }

  private void scrollAt(double y) {
    int last = Math.max(0, menu.state.getIntOr("pages", 0) - 1);
    int next = Math.clamp((int) Math.round((y - topPos - 68) * last / 70.0), 0, last);
    if (next != menu.page) {
      menu.page = next;
      send(4, "", next);
    }
  }

  @Override
  public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
    int button = event.button();
    double x = event.x(), y = event.y();
    if (button == 0
        && menu.machine.networkMachine()
        && x >= leftPos + 311
        && x <= leftPos + 318
        && y >= topPos + 60
        && y <= topPos + 146) {
      draggingScroll = true;
      scrollAt(y);
      return true;
    }
    return super.mouseClicked(event, doubleClick);
  }

  @Override
  public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
    int button = event.button();
    double y = event.y();
    if (draggingScroll && button == 0) {
      scrollAt(y);
      return true;
    }
    return super.mouseDragged(event, dx, dy);
  }

  @Override
  public boolean mouseReleased(MouseButtonEvent event) {
    int button = event.button();
    if (draggingScroll && button == 0) {
      draggingScroll = false;
      return true;
    }
    return super.mouseReleased(event);
  }

  private static String compact(double value) {
    if (value > 0 && value < .01) return String.format(Locale.ROOT, "%.3g", value);
    if (value >= 1e9) return String.format(Locale.ROOT, "%.2fG", value / 1e9);
    if (value >= 1e6) return String.format(Locale.ROOT, "%.2fM", value / 1e6);
    if (value >= 1e3) return String.format(Locale.ROOT, "%.1fk", value / 1e3);
    return value == Math.rint(value)
        ? Long.toString((long) value)
        : String.format(Locale.ROOT, "%.2f", value);
  }

  @Override
  public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
    if (menu.machine.networkMachine()
        && x >= leftPos
        && x <= leftPos + imageWidth
        && y >= topPos + 48
        && y <= topPos + 148) {
      int next =
          Math.clamp(
              menu.page - (int) Math.signum(vertical),
              0,
              Math.max(0, menu.state.getIntOr("pages", 0) - 1));
      if (next != menu.page) {
        menu.page = next;
        send(4, menu.search, next);
      }
      return true;
    }
    return super.mouseScrolled(x, y, horizontal, vertical);
  }

  @Override
  public boolean keyPressed(KeyEvent event) {
    int key = event.key();
    if (key != 256 && getFocused() instanceof EditBox box) {
      if (key == 257 || key == 335) {
        int index = targets.indexOf(box);
        var row = row(index);
        if (row != null)
          send(row.getBooleanOr("enabled", false) ? 1 : 2, row.getStringOr("id", ""), target(index, row));
        return true;
      }
      box.keyPressed(event);
      return true;
    }
    return super.keyPressed(event);
  }
}
