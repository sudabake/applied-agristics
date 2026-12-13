"""Compatibility entry point and collision export for the approved art installer."""
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
ASSETS=ROOT/'src/main/resources/assets/appliedagristics'

def install():
    from install_alpha14_art import install as current_install
    current_install()


def collision_shapes(names, selection_boxes=None):
    statements=[]; methods=[]
    for index,name in enumerate(names):
        data=json.loads((ASSETS/f'models/block/{name}.json').read_text(encoding='utf-8'))
        elements=data.get('elements',[{'from':[0,0,0],'to':[16,16,16]}])
        if data.get('loader') == 'neoforge:composite':
            # Selection follows the housing, tank and pipes, excluding the internal cell meshes.
            elements=[element for child in data['children'].values() for element in child.get('elements',[])]
        if selection_boxes and name in selection_boxes:
            elements=[{'from':box[:3],'to':box[3:]} for box in selection_boxes[name]]
        elements=[e for e in elements if min(b-a for a,b in zip(e['from'],e['to']))>=.2]
        boxes=','.join('{'+','.join(str(v) for v in e['from']+e['to'])+'}' for e in elements)
        statements.append(f'        shape{index}();')
        methods.append(f'    private static void shape{index}() {{ add("'+name+'",new double[][]{'+boxes+'}); }')
    source='''package io.github.sudabake.appliedagristics.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.*;
import java.util.*;

/** Generated from the installed model geometry by tools/install_art_resources.py. */
public final class MachineShapes {
    private static final Map<String,VoxelShape[]> SHAPES=new HashMap<>();
    static {
'''+ '\n'.join(statements)+'''
    }
'''+ '\n'.join(methods)+'''
    private static void add(String name,double[][] boxes) {
        var shapes=new VoxelShape[4];
        for (int turn=0;turn<4;turn++) {
            VoxelShape shape=Shapes.empty();
            for (var box:boxes) {
                double x=box[0],z=box[2],X=box[3],Z=box[5];
                for (int n=0;n<turn;n++) { double previous=x; x=16-Z; Z=X; X=16-z; z=previous; }
                shape=Shapes.or(shape,net.minecraft.world.level.block.Block.box(x,box[1],z,X,box[4],Z));
            }
            shapes[turn]=shape.optimize();
        }
        SHAPES.put(name,shapes);
    }
    public static VoxelShape get(String name,Direction facing,boolean formed) {
        if (formed && !name.equals("me_bio_cultivator") && !name.equals("early_planter") && !name.equals("me_infusion_altar")) return Shapes.block();
        var shapes=SHAPES.get(name); if (shapes==null) return Shapes.block();
        return shapes[switch(facing) { case SOUTH -> 0; case WEST -> 1; case NORTH -> 2; default -> 3; }];
    }
    private MachineShapes() {}
}
'''
    (ROOT/'src/main/java/io/github/sudabake/appliedagristics/block/MachineShapes.java').write_text(source,encoding='utf-8',newline='\n')


if __name__=='__main__': install()
