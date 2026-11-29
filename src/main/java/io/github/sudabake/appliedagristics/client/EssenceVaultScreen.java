package io.github.sudabake.appliedagristics.client;
import appeng.util.Icon;

import io.github.sudabake.appliedagristics.registry.StackTags;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.StyleManager;
import io.github.sudabake.appliedagristics.menu.MachineMenu;
import io.github.sudabake.appliedagristics.network.Messages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** Read-only list; extraction is available through the connected AE network. */
public final class EssenceVaultScreen extends AEBaseScreen<MachineMenu> {
    private final appeng.client.gui.widgets.IconButton recoveryWarning;
    public EssenceVaultScreen(MachineMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,StyleManager.loadStyleDoc("/screens/appliedagristics_vault.json"));
        recoveryWarning=addToLeftToolbar(new appeng.client.gui.widgets.IconButton(button -> {}) {
            @Override protected appeng.util.Icon getIcon() { return Icon.INVALID; }
            @Override public java.util.List<Component> getTooltipMessage() {
                return java.util.List.of(Component.translatable("gui.appliedagristics.inventory_unresolved",menu.state.getIntOr("unresolved", 0)));
            }
        });
        addToLeftToolbar(new appeng.client.gui.widgets.IconButton(b -> switchToScreen(new VaultPriorityScreen(this))) {
            @Override protected appeng.util.Icon getIcon() { return Icon.PRIORITY; }
            @Override public java.util.List<Component> getTooltipMessage() { return java.util.List.of(Component.translatable("gui.ae2.Priority")); }
        });
    }
    @Override public void drawBG(GuiGraphicsExtractor graphics,int offsetX,int offsetY,int mouseX,int mouseY,float partialTick) {
        super.drawBG(graphics,offsetX,offsetY,mouseX,mouseY,partialTick);
        for (var slot:menu.slots) Blitter.icon(Icon.SLOT_BACKGROUND).dest(leftPos+slot.x-1,topPos+slot.y-1).blit(graphics);
    }
    @Override public void drawFG(GuiGraphicsExtractor graphics,int offsetX,int offsetY,int mouseX,int mouseY) {
        super.drawFG(graphics,offsetX,offsetY,mouseX,mouseY);
        graphics.text(font,font.plainSubstrByWidth(capacityLabel().getString(),160),8,105,0xFF404054,false);
        var rows=menu.state.getListOrEmpty("rows");
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompoundOrEmpty(i); var stack=StackTags.read(minecraft.level.registryAccess(),row.getCompoundOrEmpty("item")); int y=22+i*17;
            graphics.item(stack,9,y);
            graphics.text(font,font.plainSubstrByWidth(stack.getHoverName().getString(),89),29,y+1,0xFF404054,false);
            String count=Long.toString(row.getLongOr("count", 0L)); graphics.text(font,count,29,y+9,0xFF404054,false);
        }
        int pages=menu.state.getIntOr("pages", 0);
        if (pages>1) {
            graphics.fill(164,22,167,90,0xFF777789);
            int thumb=Math.max(8,68*4/Math.max(4,menu.state.getIntOr("types", 0)));
            int y=22+(68-thumb)*menu.page/(pages-1);
            graphics.fill(164,y,167,y+thumb,0xFFBBBBD0);
        }
    }
    private Component capacityLabel() {
        long capacity=menu.state.contains("capacity") ? menu.state.getLongOr("capacity", 0L) : -1;
        return Component.translatable("gui.appliedagristics.vault_capacity",capacity<0 ? "∞" : Long.toString(capacity));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float partialTick) {
        super.extractRenderState(graphics,mouseX,mouseY,partialTick);
        if (mouseX>=leftPos+8 && mouseX<leftPos+8+Math.min(160,font.width(capacityLabel()))
                && mouseY>=topPos+104 && mouseY<topPos+115) {
            graphics.setComponentTooltipForNextFrame(font,java.util.List.of(capacityLabel(),
                    Component.translatable("gui.appliedagristics.vault_capacity_hint")),mouseX,mouseY);
        }
    }
    @Override protected void updateBeforeRender() { super.updateBeforeRender(); recoveryWarning.setVisibility(menu.state.getIntOr("unresolved", 0)>0); setTextContent("state",Component.translatable("gui.appliedagristics.vault_readonly",menu.state.getIntOr("types", 0))); }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (x>=leftPos && x<leftPos+176 && y>=topPos+22 && y<topPos+98) {
            menu.page=Math.clamp(menu.page-(int)Math.signum(vertical),0,Math.max(0,menu.state.getIntOr("pages", 0)-1));
            ClientPacketDistributor.sendToServer(new Messages.Control(menu.machine.getBlockPos(), menu.containerId, menu.sessionToken,4,"",menu.page,ItemStack.EMPTY)); return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }
}
