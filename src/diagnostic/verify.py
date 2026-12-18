"""Independent oracle for the vanilla fixture. These labels are never used to infer motion."""
from report import load

results={r["scenario"]:r for r in load("results")}
assert len(results)==10
for name,record in results.items():
    assert all(sorted(record["supports"])==s for s in record["sensitivity"])
    def truth(parts):
        return {record["truth"][p].split("/")[-1] for p in parts}
    if name in {"bow","left","sword","unarmed","zombie"}:
        assert truth(record["supports"])=={"rightLeg","leftLeg"}
        assert truth(record["dominant"]["attack"])=={"rightArm","leftArm"}
    if name in {"bow","left","sword"}:
        hand=record["anchor"][0]
        assert truth([str(hand)+".1"])==({"leftArm"} if name=="left" else {"rightArm"})
        assert record["masked"]=={"binding":hand,"visible":False}
    if name=="horse":
        assert truth(record["supports"])=={"leftFrontLeg","rightFrontLeg","leftHindLeg","rightHindLeg"}
        rear=record["representative"]["rear"]
        assert truth(rear["support_trace"][16])=={"leftHindLeg","rightHindLeg"}
        assert "tail" in truth(rear["floor"])
        assert len(rear["support_trace"][-1])==4
    if name=="wither":
        assert {tuple(truth(record["dominant"][k])) for k in ("axisA","axisB","look")}=={
            ("left_head",),("right_head",),("center_head",)}
    if name=="dragon":
        assert len(record["pairs"]["flap"])==2
        assert truth(p for pair in record["pairs"]["flap"] for p in pair)=={
             "leftWing","rightWing","left_wing_tip","right_wing_tip"}
        assert len(record["truth"])>record["unique"]
    if name in {"slime","silverfish","dragon","wither"}:
        assert not record["supports"]
assert results["slime"]["collective"]==["compress"]
assert max(results["silverfish"]["changes"]["idle"].values())>0
assert max(results["silverfish"]["changes"]["walk"].values())==0
assert results["bow"]["routes"]==results["left"]["routes"]==["bow"]
assert results["sword"]["routes"]==results["unarmed"]["routes"]==["melee"]
print("OK: ground, pose reversal, deformation, independent axes, bilateral motion, hand masking and goal changes")
