package io.github.sudabake.appliedagristics.client;

import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

@EventBusSubscriber(modid="appliedagristics",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class JoinedFrame extends BakedModelWrapper<BakedModel> {
    private static final ResourceLocation FRAME=ResourceLocation.fromNamespaceAndPath("appliedagristics","planter_frame");
    private static final ModelProperty<byte[]> FACES=new ModelProperty<>();
    // Clockwise from screen up. A missing diagonal only affects two joined edges.
    private static final int[] TILE={0,24,0,24,1,12,1,25,0,24,0,24,1,12,1,25,8,16,8,16,4,6,4,20,8,16,8,16,9,22,9,17,0,24,0,24,1,12,1,25,0,24,0,24,1,12,1,25,8,16,8,16,4,6,4,20,8,16,8,16,9,22,9,17,3,13,3,13,2,14,2,30,3,13,3,13,2,14,2,30,5,15,5,15,7,33,7,44,5,15,5,15,21,36,21,34,3,13,3,13,2,14,2,30,3,13,3,13,2,14,2,30,11,29,11,29,23,37,23,32,11,29,11,29,10,35,10,47,0,24,0,24,1,12,1,25,0,24,0,24,1,12,1,25,8,16,8,16,4,6,4,20,8,16,8,16,9,22,9,17,0,24,0,24,1,12,1,25,0,24,0,24,1,12,1,25,8,16,8,16,4,6,4,20,8,16,8,16,9,22,9,17,3,27,3,27,2,28,2,26,3,27,3,27,2,28,2,26,5,31,5,31,7,45,7,42,5,31,5,31,21,40,21,39,3,27,3,27,2,28,2,26,3,27,3,27,2,28,2,26,11,19,11,19,23,43,23,38,11,19,11,19,10,46,10,18};
    private static final Direction[] SIDES=Direction.values();
    private static final java.util.Set<String> PARTS=java.util.Set.of(
        "planter_frame","network_planter","seed_storage","essence_vault","me_network_access",
        "planter_input_port","planter_output_port","planter_speed_module","planter_parallel_module","planter_conversion_module");
    private static boolean part(ResourceLocation id){
        return id!=null && id.getNamespace().equals(FRAME.getNamespace()) && PARTS.contains(id.getPath());
    }
    private final BakedModel[] tiles;
    private JoinedFrame(BakedModel base,BakedModel[] tiles){super(base);this.tiles=tiles;}
    private static ModelResourceLocation id(int i){
        return ModelResourceLocation.standalone(FRAME.withPath("block/frame_join/"+i));
    }
    @SubscribeEvent public static void register(ModelEvent.RegisterAdditional event){
        for(int i:java.util.Arrays.stream(TILE).distinct().toArray()) if(i!=0) event.register(id(i));
    }
    @SubscribeEvent public static void wrap(ModelEvent.ModifyBakingResult event){
        var models=event.getModels();
        BakedModel[] tiles=new BakedModel[48];
        for(int i:java.util.Arrays.stream(TILE).distinct().toArray()) if(i!=0) tiles[i]=models.get(id(i));
        for(var key:java.util.List.copyOf(models.keySet())) {
            if(part(key.id()) && !key.getVariant().equals("inventory")) models.put(key,new JoinedFrame(models.get(key),tiles));
        }
    }
    private static final int[] DX={0,1,1,1,0,-1,-1,-1}, DY={1,1,0,-1,-1,-1,0,1};
    private static int bit(int x,int y,int z){return 1<<(13+x+3*y+9*z);}
    static int mask(Direction face,int near){
        Direction up=face==Direction.UP?Direction.NORTH:face==Direction.DOWN?Direction.SOUTH:Direction.UP;
        Direction right=face.getAxis().isVertical()?Direction.EAST:face.getCounterClockWise();
        int mask=0;
        for(int i=0;i<8;i++){
            int u=DX[i],v=DY[i];
            if((near&bit(u*right.getStepX()+v*up.getStepX(),v*up.getStepY(),
                       u*right.getStepZ()+v*up.getStepZ()))!=0) mask|=1<<i;
        }
        return mask;
    }
    @Override public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData input){
        var data=super.getModelData(level,pos,state,input);
        var cursor=new BlockPos.MutableBlockPos();
        int near=0;
        for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++) for(int z=-1;z<=1;z++){
            int dist=Math.abs(x)+Math.abs(y)+Math.abs(z);
            if(dist==0||dist==3)continue;
            if(part(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(cursor.setWithOffset(pos,x,y,z)).getBlock()))) near|=bit(x,y,z);
        }
        if(near==0)return data;
        byte[] indices=new byte[6];
        for(Direction f:SIDES)indices[f.ordinal()]=(byte)TILE[mask(f,near)];
        return data.derive().with(FACES,indices).build();
    }
    // Crop a full cube quad in its own UV orientation. Only axis-aligned faces are used.
    private static BakedQuad crop(BakedQuad q,float left,float top,float right,float bottom){
        int[] src=q.getVertices(),dst=src.clone();
        int stride=src.length/4;
        for(int i=0;i<4;i++){
            int a=i*stride,b=((i+1)%4)*stride,c=((i+3)%4)*stride;
            float u=(i<2?left:right)/16f, v=(i==0||i==3?top:bottom)/16f;
            float x=i<2?u:1-u,y=i==0||i==3?v:1-v;
            for(int k=0;k<=5;k++){
                if(k==3)continue;
                float start=Float.intBitsToFloat(src[a+k]);
                float along=Float.intBitsToFloat(src[b+k])-start,across=Float.intBitsToFloat(src[c+k])-start;
                dst[a+k]=Float.floatToRawIntBits(start+along*(i%2==0?y:x)+across*(i%2==0?x:y));
            }
        }
        return new BakedQuad(dst,q.getTintIndex(),q.getDirection(),q.getSprite(),q.isShade(),q.hasAmbientOcclusion());
    }
    private record Key(BakedQuad panel,BakedQuad frame){}
    private final java.util.concurrent.ConcurrentMap<Key,List<BakedQuad>> joined=new java.util.concurrent.ConcurrentHashMap<>();
    private static List<BakedQuad> combine(Key k){
        var f=k.frame();
        return List.of(crop(f,0,0,16,2),crop(f,0,14,16,16),crop(f,0,2,2,14),crop(f,14,2,16,14),crop(k.panel(),2,2,14,14));
    }
    @Override public List<BakedQuad> getQuads(BlockState state,Direction face,RandomSource random,ModelData data,RenderType type){
        byte[] indices=data.get(FACES);
        if(face!=null&&indices!=null){
            BakedModel tile=tiles[indices[face.ordinal()]];
            if(tile!=null){
                var border=tile.getQuads(state,face,random,ModelData.EMPTY,null);
                var original=super.getQuads(state,face,random,data,type);
                if(original.size()!=1 || border.size()!=1)return original;
                var panel=original.get(0);
                if(panel.getSprite().contents().name().getPath().equals("block/planter_frame"))return border;
                return joined.computeIfAbsent(new Key(panel,border.get(0)),JoinedFrame::combine);
            }
        }
        return super.getQuads(state,face,random,data,type);
    }
}
