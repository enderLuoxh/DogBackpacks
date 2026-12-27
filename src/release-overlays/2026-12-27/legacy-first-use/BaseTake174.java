import java.util.*;
/** Pure BASE inventory plan after exact Paper recipe identity, matrix types and event acceptance; no Bukkit writes. */
final class BaseTake174 {
 static final List<String> MATERIALS=List.of("STRING","LEATHER","STRING","STRING","CHEST","STRING","LEATHER","LEATHER","LEATHER");
 enum Action { PICKUP, SHIFT, UNSUPPORTED }
 enum Status { OK, INVALID, NO_ROOM }
 record Cell(String id,int count, boolean hasComponents,boolean remainder) {}
 record Plan(Status status,int count,List<Integer> targetSlots,List<Integer> after,boolean toCursor) {}
 static Plan plan(List<Cell> input,Action action,boolean emptyCursor,List<Boolean> mainAndHotbarEmpty){
  if(input.size()!=9||mainAndHotbarEmpty.size()!=36||action==Action.UNSUPPORTED)return fail(Status.INVALID);
  int batches=64;
  for(int i=0;i<9;i++){var c=input.get(i);if(c.count<=0||c.count>64||c.remainder||c.hasComponents||!MATERIALS.get(i).equals(c.id))return fail(Status.INVALID);batches=Math.min(batches,c.count);}
  var dest=new ArrayList<Integer>();
  if(action==Action.PICKUP){if(!emptyCursor)return fail(Status.NO_ROOM);batches=1;}
  else{for(int i=8;i>=0&&dest.size()<batches;i--)if(mainAndHotbarEmpty.get(i))dest.add(i);for(int i=35;i>=9&&dest.size()<batches;i--)if(mainAndHotbarEmpty.get(i))dest.add(i);batches=dest.size();}
  if(batches==0)return fail(Status.NO_ROOM);
  var after=new ArrayList<Integer>();for(var c:input)after.add(c.count-batches);
  return new Plan(Status.OK,batches,List.copyOf(dest),List.copyOf(after),action==Action.PICKUP);
 }
 static Plan fail(Status status){return new Plan(status,0,List.of(),List.of(),false);}
 public static void main(String[] args){
  var m=MATERIALS.stream().map(v->new Cell(v,3,false,false)).toList();
  var full=new ArrayList<>(Collections.nCopies(36,false));var two=new ArrayList<>(full);two.set(2,true);two.set(35,true);
  var once=plan(m,Action.PICKUP,true,full);
  if(!once.toCursor||once.count!=1||once.after.stream().anyMatch(v->v!=2))throw new AssertionError();
  var shift=plan(m,Action.SHIFT,true,two);
  if(shift.count!=2||shift.toCursor||!shift.targetSlots.equals(List.of(2,35))||shift.after.stream().anyMatch(v->v!=1))throw new AssertionError();
  if(plan(m,Action.SHIFT,true,full).status!=Status.NO_ROOM||plan(m,Action.PICKUP,false,two).status!=Status.NO_ROOM||plan(m,Action.UNSUPPORTED,true,two).status!=Status.INVALID)throw new AssertionError();
  var custom=new ArrayList<>(m);custom.set(4,new Cell("CHEST",3,true,false));if(plan(custom,Action.SHIFT,true,two).status!=Status.INVALID)throw new AssertionError();
  System.out.println("BASE174_PURE_PLAN_PASS_NO_NATIVE_TRANSACTION");
 }
}
