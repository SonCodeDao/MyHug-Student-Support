import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {test} from 'node:test';
import {createFloorPlan,floorCounts} from '../../main/resources/static/js/campus-interiors.js';

test('Every academic room has one placement on its real floor in its own campus',()=>{
  const data=JSON.parse(readFileSync(new URL('../../main/resources/data/myhug-campus.json',import.meta.url),'utf8'));
  const placements=[];
  for(const campus of ['cs1','cs2'])for(const [code,count] of Object.entries(floorCounts))for(let floor=0;floor<count;floor++){
    const rooms=data.rooms.filter(r=>r.placeId===`${campus}-${code}`);
    const plan=createFloorPlan(code,floor,rooms);
    assert.equal(new Set(plan.items.map(i=>i.id)).size,plan.items.length);
    for(const item of plan.items){
      assert.ok(item.name&&item.description);
      assert.ok(item.x>=0&&item.x+item.w<=1200&&item.y>=0&&item.y+item.h<=850);
      if(item.academic){assert.equal(rooms.find(r=>r.code===item.id).floor,floor);placements.push(`${campus}:${item.id}`);}
      if(item.door){const [x,y]=item.door;assert.ok(x>=item.x&&x<=item.x+item.w);assert.ok(y===item.y||y===item.y+item.h||item.w<60);}
    }
    if(!plan.outdoors){
      for(const type of ['stairs','lift','wc','exit'])assert.ok(plan.items.some(i=>i.type===type));
      const spaces=plan.items.filter(i=>i.w>60);
      for(let i=0;i<spaces.length;i++)for(let j=i+1;j<spaces.length;j++){
        const a=spaces[i],b=spaces[j];assert.ok(a.x+a.w<=b.x||b.x+b.w<=a.x||a.y+a.h<=b.y||b.y+b.h<=a.y,`${code} ${floor}: ${a.id} overlaps ${b.id}`);
      }
    }
  }
  assert.equal(placements.length,data.rooms.length);assert.equal(new Set(placements).size,data.rooms.length);
});
test('Unknown buildings, fractional floors and missing floors are rejected',()=>{
  for(const [code,floor] of [['OTHER',0],['A',99],['A',-1],['A',1.5]])assert.throws(()=>createFloorPlan(code,floor));
});
