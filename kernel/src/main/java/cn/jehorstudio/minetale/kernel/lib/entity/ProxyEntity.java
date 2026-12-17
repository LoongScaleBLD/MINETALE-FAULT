package cn.jehorstudio.minetale.kernel.lib.entity;

import cn.jehorstudio.minetale.kernel.contract.CapabilityContract;
import cn.jehorstudio.minetale.kernel.contract.Requirement;
import cn.jehorstudio.minetale.kernel.lib.entity.render.EntityStateSnapshot;
import cn.jehorstudio.minetale.kernel.runtime.RuntimeSide;

import java.util.UUID;

@CapabilityContract(side = RuntimeSide.SERVER, requirement = Requirement.REQUIRE)
public interface ProxyEntity {
    // 创建一个代理实体，返回成功与否
    boolean createProxyEntity(UUID entityID, UUID creatorID, EntityInitialSnapshot init);

    // 删除指定代理实体，返回成功与否
    boolean removeProxyEntity(UUID entityID);

    // 设置代理实体的变换
    void setTransform(UUID entityID, EntityStateSnapshot snapshot);
}
