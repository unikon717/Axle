"""Generate a loader-specific source tree from the selected Minecraft sources.
Run after :assembleSources :processResources. The two loaders have distinct class
names so a combined distribution never loads the other loader's adapters.
"""
import json,re,sys,shutil
from pathlib import Path

base=Path(__file__).resolve().parent
mc=sys.argv[1]
if mc not in '1.21.1 1.21.11 26.1.2 26.2 26.3 26.4'.split(): sys.exit('Unsupported target')
old=mc=='1.21.1'
mapped=mc.startswith('1.')
render=mc in ('26.3','26.4')
hud=mc in ('26.2','26.3','26.4')
source=base.parent/'build'/mc
root=base/'build'/mc/'port'
resources=root/'resources'
src=root/'java/dev/unikon/axlefab'
if not (source/'generated/axle/dev/unikon/axle/Axle.java').exists():
    sys.exit('Run the NeoForge assembleSources and processResources tasks first.')
if root.exists():
    for f in root.rglob('*'):
        if f.is_file(): f.unlink()
resources.mkdir(exist_ok=True,parents=True)
shutil.copytree(base.parent/'src/main/resources/assets',resources/'assets',dirs_exist_ok=True)
mix=json.loads((source/'resources/main/axle.mixins.json').read_text())
mix['package']='dev.unikon.axlefab.mixin'
mix['client']=[m for m in mix['client'] if m not in ('client.FirstPersonPoseMixin','client.EnhancedVisionSprintMixin','client.PresenceFootstepsMixin')]
mix['client']+=['client.FabricHands','client.FabricInput','client.FabricFov','client.FabricHud','client.FabricCamera']
mix['mixins'].append('FabricFall')
if mc in ('26.3', '26.4'):
    mix['client'].append('client.ShaderStackMixin')
(resources/'axle-fabric.mixins.json').write_text(json.dumps(mix,indent=2))
version=re.search(r'mod_version=([^\n]+)',(base.parent/'gradle.properties').read_text())[1].strip()
meta=dict(schemaVersion=1,id="axle",version=version,name="Axle",authors=["Unikon"],license="MIT",
    description="Momentum-based movement, wall jumps and mantles.",
    contact={'sources':'https://github.com/unikon717/Axle'},
    entrypoints={'main':['dev.unikon.axlefab.Axle'],'client':['dev.unikon.axlefab.client.AxleClient']},
    mixins=['axle-fabric.mixins.json'],accessWidener="axle.accesswidener",
    depends={'minecraft':mc,'fabricloader':'>=0.20.1','fabric-api':'*','java':'>=21' if mapped else '>=25'})
(resources/'fabric.mod.json').write_text(json.dumps(meta,indent=2))
(resources/'axle.accesswidener').write_text("""accessWidener v2 named
accessible class net/minecraft/client/model/geom/ModelPart$Polygon
accessible class net/minecraft/client/model/geom/ModelPart$Vertex
accessible field net/minecraft/client/model/geom/ModelPart$Cube polygons [Lnet/minecraft/client/model/geom/ModelPart$Polygon;
""".replace("v2 named","v2 official" if not mapped else "v2 named"))
def write(name,s):
    p=src/(name+'.java')
    p.parent.mkdir(exist_ok=True,parents=True)
    p.write_text(s.replace('dev.unikon.axle.', 'dev.unikon.axlefab.').replace('package dev.unikon.axle;', 'package dev.unikon.axlefab;'),encoding='utf8')
if mc in ('26.3', '26.4'):
    compiler = 'com.mojang.renderpearl.frontend.shaders' if mc == '26.3' else 'com.mojang.blaze3d.pipeline'
    write('mixin/client/ShaderStackMixin', (base/'src/ShaderStackMixin.java').read_text(encoding='utf8')
          .replace('com.mojang.blaze3d.pipeline', compiler))
    write('client/ShaderWorkerStack', (base/'src/ShaderWorkerStack.java').read_text(encoding='utf8'))
for name in ['Axle','client/AxleClient','config/Config']:
    s=(base/'src'/(name.split('/')[-1]+'.java')).read_text()
    if mapped:s=s.replace('serverboundPlay()', 'playC2S()').replace('clientboundPlay()', 'playS2C()')
    else:
        s=s.replace('ClientCommandManager','ClientCommands').replace('ServerEntityWorldChangeEvents','ServerEntityLevelChangeEvents').replace('AFTER_PLAYER_CHANGE_WORLD','AFTER_PLAYER_CHANGE_LEVEL')
    if hud:s=s.replace('mc.setScreen(', 'mc.gui.setScreen(')
    if old and name=='client/AxleClient':
        s=s.replace('TraversalAnimationIntent.register();','TraversalAnimationIntent.register();\n        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(FirstPersonTraversal::renderWallHands);')
    write(name,s)
for f in (source/'generated/axle/dev/unikon/axle').rglob('*.java'):
    k=f.stem
    if k in ('Axle','AxleClient','FirstPersonPoseMixin','PresenceFootstepsMixin','EnhancedVisionSprintMixin'):continue
    s=f.read_text(encoding='utf8')
    s=re.sub(r'(?m)^(?:import net.neoforged.*| *@(?:SubscribeEvent|EventBusSubscriber).*)\n','',s)
    s=s.replace('net.neoforged.fml.ModList.get()', 'ModList.get()').replace('ModList.get()', 'net.fabricmc.loader.api.FabricLoader.getInstance()').replace('.isLoaded("', '.isModLoaded("')
    s=s.replace('FMLPaths.CONFIGDIR.get()', 'net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()')
    s=s.replace('CommonHooks.onLivingJump(player);','').replace('!player.isInFluidType()', '!player.isInWater() && !player.isInLava()')
    s=s.replace('getFriction(player.level(), below, player)','getBlock().getFriction()')
    s=s.replace('state.getSoundType(level, pos, player)','state.getSoundType()')
    if k=='SlideController':
        s=s.replace('player.getForcedPose()', 'null').replace('player.setForcedPose(Pose.CROUCHING);','').replace('player.setForcedPose(restoredForcedPose);','')
    if k in ('SlideConfig','VisualConfig'):
        s=s.replace('ModConfigSpec','Config').replace('SPEC = builder.build();','SPEC = builder.build("axle-'+k.lower()+'");')
    if k=='SlideNetwork':
        s=s[:s.index('    public static void register')]+s[s.index('    public static void publishClientState'):]
        s=re.sub(r'(net.neoforged.neoforge.client.network.Client)?PacketDistributor.sendToServer','dev.unikon.axle.client.AxleClient.send',s)
        s=s.replace('private static void serverIntent','public static void serverIntent').replace('private static void clientState','public static void clientState')
        s=s.replace('IPayloadContext context','Player sender').replace('context.player()', 'sender')
    if k=='ServerSlideEvents':
        s=s[:s.index('    public static void mantleBoostFall')]+s[s.index('    public static void changedDimension'):]
        s=s.replace('PlayerEvent.PlayerChangedDimensionEvent event','Player player').replace('        Player player = event.getEntity();','')
        s=s.replace('PlayerTickEvent.Post event','ServerPlayer server').replace('        if (!(event.getEntity() instanceof ServerPlayer server)) return;','')
    if k in ('ServerSlideEvents','SlideNetwork'):
        s=s.replace('PacketDistributor.', 'dev.unikon.axle.Axle.')
    if k=='SlideClientEvents':
        s=s.replace('MovementInputUpdateEvent event','net.minecraft.client.player.LocalPlayer player').replace('event.getInput()','player.input').replace('        var player = event.getEntity();','')
        s=s.replace('void sprintFov(ComputeFovModifierEvent event)', 'float sprintFov(Player player,float base)').replace('        var player = event.getPlayer();','').replace('if (!player.isLocalPlayer()) return;', 'if (!player.isLocalPlayer()) return base;').replace('        float base = event.getNewFovModifier();','').replace('event.setNewFovModifier(', 'return (')
        s=s[:s.index('    /** Only the visible')]+s[s.index('    public static void postTick'):]
        s=s.replace('PlayerTickEvent.Post event','Player player').replace('            Player player = event.getEntity();','').replace('event.getEntity()', 'player')
        s=s[:s.index('    public static void omniCommands')]+s[s.index('    public static void leaveWorld'):]
        s=s.replace('ClientPlayerNetworkEvent.LoggingOut event','')
    if k=='SlideCameraEffects':
        s=s.replace('void apply(ViewportEvent.ComputeCameraAngles event, Player player)', 'void apply(org.joml.Quaternionf stack, Player player,float partial)').replace('event.getPartialTick()','partial').replace('event.getYaw()', 'player.getYRot()')
        s=s.replace('event.setRoll(event.getRoll() +','stack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(').replace('event.setPitch(event.getPitch() +','stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(')
        s=s.replace('ledgeCue.roll()));','ledgeCue.roll())));').replace('ledgeCue.pitch()));','ledgeCue.pitch())));')
        s=s.replace('stack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(', 'stack.mul(com.mojang.math.Axis.ZP.rotationDegrees(-').replace('stack.mulPose(com.mojang.math.Axis.XP.rotationDegrees(', 'stack.mul(com.mojang.math.Axis.XP.rotationDegrees(-')
    if k=='MantleBoostHud':
        s=s[:s.index('    public static void register')]+s[s.index('    private static void render'):]
        s=s.replace('private static void render','public static void render')
    if k=='FirstPersonTraversal':
        s=s.replace('PlayerTickEvent.Post event','Player p').replace('        Player p = event.getEntity();','')
        s=s.replace('RenderHandEvent event','HandFrame event')
        if old:
            s=s.replace('RenderLevelStageEvent event','net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext event').replace('        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;', '')
            s=s.replace('event.getCamera()', 'mc.gameRenderer.getMainCamera()')
            s=s.replace('var pose = event.getPoseStack().last();','var pose = event.matrixStack().last();')
            s=s.replace('var state = SlideController.state(player);','''if (hidesDefaultHands(player)) {
            event.setCanceled(true);
            return;
        }
        float drop=player.getMainHandItem().isEmpty() && event.getHand()==InteractionHand.MAIN_HAND
                ? emptyArmDrop(player,event.getPartialTick()) : itemDrop(player,event.getPartialTick());
        event.getPoseStack().translate(0,-drop,.10F*drop);
        var state = SlideController.state(player);''')
    write(f.relative_to(source/'generated/axle/dev/unikon/axle').as_posix()[:-5],s)
head="""package dev.unikon.axle.mixin.client;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.client.*;
import net.minecraft.client.player.*;
import net.minecraft.client.renderer.*;
import net.minecraft.world.InteractionHand;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.unikon.axle.client.*;
"""
write('mixin/client/FabricInput',head+"""
@Mixin(LocalPlayer.class)
abstract class FabricInput {
    @Inject(method="aiStep", at=@At(value="INVOKE", target="TICK", shift=At.Shift.AFTER))
    private void axle$keys(CallbackInfo ci){
        SlideClientEvents.input((LocalPlayer)(Object)this);
    }
}
""".replace('TICK','Lnet/minecraft/client/player/'+('Input;tick(ZF)V' if old else 'ClientInput;tick()V')))
write('mixin/client/FabricFov',head+"""
@Mixin(AbstractClientPlayer.class)
abstract class FabricFov {
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method="FOV",at=@At("RETURN"))
    private float axle$fov(float value){return SlideClientEvents.sprintFov((AbstractClientPlayer)(Object)this,value);}
}
""".replace('FOV','getFieldOfViewModifier' if not old else 'getFieldOfViewModifier'))
write('mixin/FabricFall',head.replace('mixin.client','mixin')+"""
@Mixin(net.minecraft.world.entity.player.Player.class)
abstract class FabricFall {
    @ModifyVariable(method="causeFallDamage",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private DIST axle$fall(DIST d){
        var p=(net.minecraft.world.entity.player.Player)(Object)this;
        var s=dev.unikon.axle.movement.SlideController.state(p);
        if(d<=3 || p.tickCount>s.mantleFallGraceUntil)return d;
        s.mantleFallGraceUntil=-1;
        return d-2;
    }
}
""".replace('DIST','float' if old else 'double'))
graphics='net.minecraft.client.gui.'+('GuiGraphics' if mapped else 'GuiGraphicsExtractor')
write('mixin/client/FabricHud',head+"""
@Mixin(net.minecraft.client.gui.HUD.class)
abstract class FabricHud {
    @Inject(method="EXTRACT",at=@At("TAIL"))
    private void axle$hud(GRAPHICS graphics, DELTA CallbackInfo ci){MantleBoostHud.render(graphics);}
}
""".replace('HUD','Hud' if hud else 'Gui').replace('EXTRACT','render' if mapped else 'extractRenderState').replace('GRAPHICS',graphics).replace('DELTA','' if mc=='26.4' else 'DeltaTracker delta,'))
renderer='FirstPersonHandsAndItemsRenderer' if render else 'ItemInHandRenderer'
method='submitArmWithItem' if hud else 'renderArmWithItem'
buf='MultiBufferSource' if old else 'SubmitNodeCollector'
playerargs='net.minecraft.client.renderer.state.level.PlayerRenderState player, net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState items,' if render else 'AbstractClientPlayer player,'
write('client/HandFrame',head.replace('mixin.client','client')+"""
public final class HandFrame {
    private final PoseStack pose;
    private final BUFFER collector;
    private final InteractionHand hand;
    private final int light;
    private final float partial;
    public boolean cancel;
    public HandFrame(PoseStack pose,BUFFER collector,InteractionHand hand,int light,float partial){
        this.pose=pose;this.collector=collector;this.hand=hand;this.light=light;this.partial=partial;
    }
    public void setCanceled(boolean value){cancel=value;}
    public PoseStack getPoseStack(){return pose;}
    public BUFFER getSubmitNodeCollector(){return collector;}
    public float getPartialTick(){return partial;}
    public int getPackedLight(){return light;}
    public InteractionHand getHand(){return hand;}
}
""".replace('BUFFER',buf))
write('mixin/client/FabricHands',head+"""
@Mixin(RENDERER.class)
abstract class FabricHands {
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="METHOD")
    private void axle$arm(PLAYER float partial,float pitch,InteractionHand hand,float swing,
        net.minecraft.world.item.ItemStack item,float equip,PoseStack pose,BUFFER buffer,int light,
        com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original){
        pose.pushPose();
        try{
            var frame=new HandFrame(pose,buffer,hand,light,partial);
            FirstPersonTraversal.render(frame);
            if(!frame.cancel)original.call(ARGS partial,pitch,hand,swing,item,equip,pose,buffer,light);
        }finally{pose.popPose();}
    }
}
""".replace('RENDERER',renderer).replace('METHOD',method).replace('PLAYER',playerargs).replace('BUFFER',buf).replace('ARGS','player,items,' if render else 'player,'))

write('mixin/client/FabricCamera',head+"""
@Mixin(Camera.class)
abstract class FabricCamera {
    @Inject(method="setRotation(FF)V",at=@At("TAIL"))
    private void axle$lean(float yaw,float pitch,CallbackInfo ci){
        Minecraft mc=Minecraft.getInstance();
        Camera camera=(Camera)(Object)this;
        if(mc.player!=null && mc.getCameraEntity()==mc.player && mc.options.getCameraType().isFirstPerson()
                && camera==mc.gameRenderer.getMainCamera()){
            SlideCameraEffects.apply(camera.rotation(),mc.player,mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
        }
    }
}
""".replace('getMainCamera()', 'mainCamera()' if hud else 'getMainCamera()').replace('getDeltaTracker()', 'getTimer()' if old else 'getDeltaTracker()'))
