const assert = require('node:assert/strict');
const {test} = require('node:test');
const {Simulation} = require('../assets/sim.js');
const advance=(s,seconds,x=0,z=0)=>{
    for(let i=0;i<Math.round(60*seconds);i++)s.tick(1/60,{x,z});
};
test('exploration, collisions, shore and flight',()=>{
    const s=new Simulation(),h=s.hero;
    assert.equal(s.city.cores.length,18);
    for(const v of s.city.cores)assert.equal(s.city.floor(v.x,v.z),0);
    h.x=-24;h.z=-5;
    const wall=s.city.walls[0];
    h.x=wall.x;h.z=wall.z+wall.d+1;
    s.city.move(h,0,-18);
    assert.ok(h.z>=wall.z+wall.d);
    assert.ok(!s.city.clear(h,{x:h.x,z:wall.z-wall.d-2}));
    s.act('fly');advance(s,2);assert.ok(h.y>=37);
    advance(s,1,0,1);assert.ok(h.z<wall.z-wall.d);
    s.act('fly');advance(s,2);assert.ok(!h.fly&&h.y<37);
    h.x=177;h.z=0;advance(s,1,1);assert.equal(h.x,177);
});
test('holding, selecting and releasing every limb in order',()=>{
    const s=new Simulation({police:false});
    const p=s.target();
    for(const [k,[dx,dy]] of [[-1,0],[1,0],[-1,1],[1,1],[0,-1]].entries()){
        s.startPull();assert.equal(s.pull.p,p);
        s.select(dx,dy);advance(s,1);
        assert.equal(s.pull.limb,k);assert.ok(s.pull.t>.45);
        assert.equal(p.missing,(1<<k)-1);
        s.release();advance(s,.45);
        assert.ok(!s.pull);assert.equal(p.missing,(2<<k)-1);
        assert.equal(s.bits.length,k+1);
    }
    assert.ok(p.down>0);assert.equal(s.heat,0);
    assert.ok(!s.people.some(o=>o.cop));
});
test('short tap, witness reaction, police response and live toggle',()=>{
    const s=new Simulation(),p=s.target();
    s.startPull();s.release();advance(s,.8);
    assert.equal(p.missing,1);assert.ok(p.talk>0);
    assert.ok(s.people.some(o=>o.mood==='scared'&&o!==p));
    assert.ok(s.people.some(o=>o.cop));assert.ok(s.heat>0);
    s.policeOn(false);
    assert.equal(s.heat,0);assert.ok(!s.people.some(o=>o.cop));
    assert.equal(new Simulation(s.state()).police,false);
});
test('core collection, local progress and healing',()=>{
    const s=new Simulation();Object.assign(s.hero,s.city.cores[2],{hp:28});
    advance(s,.1);assert.equal(s.hero.hp,100);
    const restored=new Simulation(s.state());assert.deepEqual([...restored.collected],[2]);
});
test('weapon swap, both attacks, pulse and cooldowns',()=>{
    const s=new Simulation(),p=s.target();
    s.act('shot');assert.equal(p.life,1);
    s.act('shot');assert.equal(p.life,1);
    s.act('switch');assert.equal(s.weapon,1);
    advance(s,.3);s.act('shot');
    assert.ok(p.down);assert.ok(s.fx.some(f=>f.type==='orb'));
    s.act('pulse');s.act('pulse');assert.equal(s.fx.filter(f=>f.type==='wave').length,1);
    s.act('dash');assert.ok(s.hero.z<0);
});
test('survival and respawn under pursuit',()=>{
    const s=new Simulation();s.hero.hp=10;s.heat=20;
    const cop=s.add(2,8,true);cop.attack=0;
    advance(s,.1);assert.equal(s.hero.hp,0);
    advance(s,3);assert.equal(s.hero.hp,100);assert.equal(s.heat,0);
});
