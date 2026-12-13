'use strict';
const assert=require('node:assert/strict');
const Ride=require('../assets/ride.js');
const free=()=>false;
const noop=()=>{};

for(let i=1;i<=200;i++)assert.ok(Math.abs(Ride.goal(i+1)/Ride.goal(i)-1.25)<1e-12);
const tour=Ride.fresh(),coins=[];
Ride.advance(tour,399,c=>coins.push(c));
assert.equal(tour.quest,1);
Ride.advance(tour,501,c=>coins.push(c));
assert.deepEqual(coins,[35,40]);
assert.equal(tour.quest,3);
assert.equal(tour.progress,0);
Ride.advance(tour,650,c=>coins.push(c));
assert.equal(tour.quest,4);
assert.ok(Math.abs(tour.progress-.025)<1e-12);
assert.equal(tour.coins,120);
assert.equal(Ride.select(tour,2),false);
assert.ok(Ride.select(tour,1));
assert.equal(tour.coins,65);
assert.ok(Ride.select(tour,0)&&Ride.select(tour,1));
assert.equal(tour.coins,65);
assert.deepEqual(Ride.restore(JSON.stringify(tour)),tour);
assert.deepEqual(Ride.restore('bad json'),Ride.fresh());
const rng=Ride.random(42,-3),copy=Ride.random(42,-3);
for(let i=0;i<1000;i++)assert.equal(rng(),copy());
for(const [i,j] of [[-2,-38],[1,1],[0,0],[12,-9]]){
  const v=Ride.village(i,j), r=Ride.road(v.x,v.z);
  assert.ok(Math.max(Math.abs(r.dx),Math.abs(r.dz))<.01);
}
for(let bike=0;bike<4;bike++){
  const s=Ride.fresh();s.bike=bike;
  for(let n=0;n<60*200;n++){
    Ride.step(s,{drive:true,steer:0},1/60,free,noop);
    assert.ok(Math.abs(Ride.road(s.x,s.z).dx)<.4);
  }
  assert.ok(s.km>1.3);
  assert.ok(Math.abs(s.speed*3.6-Ride.bikes[bike].speed)<.001);
  const old=s.km;
  Ride.step(s,{drive:true,steer:0},1/60,()=>true,noop);
  assert.equal(s.km,old);
  assert.equal(s.speed,0);
  Ride.step(s,{steer:0,brake:true,reverse:true},1/60,free,noop);
  assert.ok(s.speed<0);
}
console.log('Quest growth, payouts, purchases, saves, world coordinates, steering, speed and collisions OK');
