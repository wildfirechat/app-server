package cn.wildfirechat.app;

import cn.wildfirechat.pojos.*;
import cn.wildfirechat.pojos.moments.CommentPojo;
import cn.wildfirechat.pojos.moments.FeedPojo;
import cn.wildfirechat.pojos.moments.IdPojo;
import cn.wildfirechat.proto.WFCMessage;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.protobuf.Descriptors;
import com.google.protobuf.Message;
import com.google.protobuf.TextFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
IM对应事件发生时，会回调到配置地址。需要注意IM服务单线程进行回调，如果接收方处理太慢会导致推送线程被阻塞，导致延迟发生，甚至导致IM系统异常。
建议异步处理快速返回，这里收到后转到异步线程处理，并且立即返回。另外两个服务器的ping值不能太大。
 */
@RestController()
public class IMCallbackController {
    private static final Logger LOG = LoggerFactory.getLogger(IMCallbackController.class);
    private static final Gson gson = new Gson();
    /*
    用户在线状态回调
     */
    @PostMapping(value = "/im_event/user/online")
    public Object onUserOnlineEvent(@RequestBody UserOnlineStatus event) {
        LOG.info("User:{} on device:{} online status:{}", event.userId, event.clientId, event.status);
        return "ok";
    }

    /*
    用户关系变更回调
     */
    @PostMapping(value = "/im_event/user/relation")
    public Object onUserRelationUpdated(@RequestBody RelationUpdateEvent event) {
        LOG.info("User relation updated:{}", event.userId);
        return "ok";
    }

    /*
    用户信息更新回调
     */
    @PostMapping(value = "/im_event/user/info")
    public Object onUserInfoUpdated(@RequestBody InputOutputUserInfo event) {
        LOG.info("User info updated:{}", event.getUserId());
        return "ok";
    }

    /*
    发送消息回调
     */
    @PostMapping(value = "/im_event/message")
    public Object onMessage(@RequestBody OutputMessageData event) {
        LOG.info("message:{}", event.getMessageId());
        return "ok";
    }

    /*
      发送消息回调
    */
    @PostMapping(value = "/im_event/recall_message")
    public Object onRecallMessage(@RequestBody OutputRecallMessageData event) {
        LOG.info("recall message:{}", event.getUserId());
        return "ok";
    }

    /*
    物联网消息回调
     */
    @PostMapping(value = "/im_event/things/message")
    public Object onThingsMessage(@RequestBody OutputMessageData event) {
        LOG.info("message:{}", event.getMessageId());
        return "ok";
    }

    /*
    消息已读回调
    */
    @PostMapping(value = "/im_event/message_read")
    public Object onMessageRead(@RequestBody OutputReadData event) {
        LOG.info("message:{}", event.user);
        return "ok";
    }

    /*
    群组信息更新回调
     */
    @PostMapping(value = "/im_event/group/info")
    public Object onGroupInfoUpdated(@RequestBody GroupUpdateEvent event) {
        LOG.info("group info updated:{}", event.type);
        return "ok";
    }

    /*
    群组成员更新回调
     */
    @PostMapping(value = "/im_event/group/member")
    public Object onGroupMemberUpdated(@RequestBody GroupMemberUpdateEvent event) {
        LOG.info("group member updated:{}", event.type);
        return "ok";
    }

    /*
    频道信息更新回调
     */
    @PostMapping(value = "/im_event/channel/info")
    public Object onChannelInfoUpdated(@RequestBody ChannelUpdateEvent event) {
        LOG.info("channel info updated:{}", event.type);
        return "ok";
    }

    /*
    聊天室信息更新回调
     */
    @PostMapping(value = "/im_event/chatroom/info")
    public Object onChatroomInfoUpdated(@RequestBody ChatroomUpdateEvent event) {
        LOG.info("chatroom info updated:{}", event.type);
        return "ok";
    }

    /*
    聊天室成员更新回调
     */
    @PostMapping(value = "/im_event/chatroom/member")
    public Object onChatroomMemberUpdated(@RequestBody ChatroomMemberUpdateEvent event) {
        LOG.info("chatroom member updated:{}", event.type);
        return "ok";
    }

    /*
    消息审查示例。

    如果允许发送，返回状态码为200，内容为空；如果替换内容发送，返回状态码200，内容为替换过的payload内容。如果不允许发送，返回状态码403。
    注意如果没有替换内容运行原消息发送，要返回空内容，不要返回原消息！！！
    */
    @PostMapping(value = "/message/censor")
    public Object censorMessage(@RequestBody OutputMessageData event) {
        LOG.info("message:{}", event.getMessageId());
        if(event.getPayload().getSearchableContent() != null && event.getPayload().getSearchableContent().contains("testkongbufenzi")) {
            throw new ForbiddenException();
        }
        if(event.getPayload().getSearchableContent() != null && event.getPayload().getSearchableContent().contains("testzhaopian")) {
            event.getPayload().setSearchableContent(event.getPayload().getSearchableContent().replace("zhaopian", "照片"));
            return new Gson().toJson(event.getPayload());
        }
        return "";
    }

    @PostMapping(value = "/im_event/oplog")
    public Object opLog(@RequestBody OpLogEntry event) {
        StringBuffer sb = new StringBuffer("oplog ");
        if(event.getOperatorType() == OpLogEntry.OPERATOR_USER) {
            sb.append("用户操作：");
        } else if(event.getOperatorType() == OpLogEntry.OPERATOR_ROBOT) {
            sb.append("机器人操作：");
        } else if(event.getOperatorType() == OpLogEntry.OPERATOR_CHANNEL) {
            sb.append("频道操作：");
        } else if(event.getOperatorType() == OpLogEntry.OPERATOR_ADMIN) {
            sb.append("管理员操作：");
        }
        sb.append(" ");
        sb.append("来自IP：").append(event.getIp());
        sb.append(" ");
        sb.append("操作：");

        //用户侧操作记录的是topic编码，这里换成可读的操作名；
        //每个事件先把data还原成协议对象，再打印成可读摘要
        //admin/robot/channel的HTTP接口记录的是API路径，data是JSON请求体
        if("CONNECT".equals(event.getOperation())) {
            sb.append("用户连接");
        } else if("DISCONNECT".equals(event.getOperation())) {
            sb.append("用户断开");
        //消息
        } else if("MS".equals(event.getOperation())) {
            sb.append("发送消息");
            //还原协议：data是WFCMessage.Message的protobuf文本
            WFCMessage.Message message = parseProto(event.getData(), WFCMessage.Message.newBuilder());
            if(message != null) {
                //打印：转成Conversation和MessagePayload
                WFCMessage.Conversation protoConversation = message.getConversation();
                Conversation conversation = new Conversation(protoConversation.getType(), protoConversation.getTarget(), protoConversation.getLine());
                MessagePayload payload = MessagePayload.fromProtoMessageContent(message.getContent());
                sb.append("，发送者：").append(message.getFromUser());
                sb.append("，会话：").append(conversation.getType()).append("/").append(conversation.getTarget());
                sb.append("，消息类型：").append(payload.getType());
                if(payload.getSearchableContent() != null) {
                    sb.append("，内容：").append(payload.getSearchableContent());
                }
                appendProto(sb, message);
            }
        } else if("MR".equals(event.getOperation())) {
            sb.append("撤回消息");
            WFCMessage.INT64Buf request = parseProto(event.getData(), WFCMessage.INT64Buf.newBuilder());
            appendProto(sb, request);
        //用户设置/资料
        } else if("MMI".equals(event.getOperation())) {
            sb.append("修改我的资料");
            WFCMessage.ModifyMyInfoRequest request = parseProto(event.getData(), WFCMessage.ModifyMyInfoRequest.newBuilder());
            appendProto(sb, request);
        //群组
        } else if("GC".equals(event.getOperation())) {
            sb.append("创建群组");
            WFCMessage.CreateGroupRequest request = parseProto(event.getData(), WFCMessage.CreateGroupRequest.newBuilder());
            appendProto(sb, request);
        } else if("GAM".equals(event.getOperation())) {
            sb.append("添加群成员");
            WFCMessage.AddGroupMemberRequest request = parseProto(event.getData(), WFCMessage.AddGroupMemberRequest.newBuilder());
            appendProto(sb, request);
        } else if("GKM".equals(event.getOperation())) {
            sb.append("移除群成员");
            WFCMessage.RemoveGroupMemberRequest request = parseProto(event.getData(), WFCMessage.RemoveGroupMemberRequest.newBuilder());
            appendProto(sb, request);
        } else if("GQ".equals(event.getOperation())) {
            sb.append("退出群组");
            WFCMessage.QuitGroupRequest request = parseProto(event.getData(), WFCMessage.QuitGroupRequest.newBuilder());
            appendProto(sb, request);
        } else if("GD".equals(event.getOperation())) {
            sb.append("解散群组");
            WFCMessage.DismissGroupRequest request = parseProto(event.getData(), WFCMessage.DismissGroupRequest.newBuilder());
            appendProto(sb, request);
        } else if("GMI".equals(event.getOperation())) {
            sb.append("修改群信息");
            WFCMessage.ModifyGroupInfoRequest request = parseProto(event.getData(), WFCMessage.ModifyGroupInfoRequest.newBuilder());
            appendProto(sb, request);
        } else if("GMA".equals(event.getOperation())) {
            sb.append("修改我的群昵称");
            WFCMessage.ModifyGroupMemberAlias request = parseProto(event.getData(), WFCMessage.ModifyGroupMemberAlias.newBuilder());
            appendProto(sb, request);
        } else if("GMMA".equals(event.getOperation())) {
            sb.append("修改群成员昵称");
            WFCMessage.ModifyGroupMemberAlias request = parseProto(event.getData(), WFCMessage.ModifyGroupMemberAlias.newBuilder());
            appendProto(sb, request);
        } else if("GMME".equals(event.getOperation())) {
            sb.append("修改群成员附加信息");
            WFCMessage.ModifyGroupMemberExtra request = parseProto(event.getData(), WFCMessage.ModifyGroupMemberExtra.newBuilder());
            appendProto(sb, request);
        } else if("GTG".equals(event.getOperation())) {
            sb.append("转让群组");
            WFCMessage.TransferGroupRequest request = parseProto(event.getData(), WFCMessage.TransferGroupRequest.newBuilder());
            appendProto(sb, request);
        } else if("GSM".equals(event.getOperation())) {
            sb.append("设置群管理员");
            WFCMessage.SetGroupManagerRequest request = parseProto(event.getData(), WFCMessage.SetGroupManagerRequest.newBuilder());
            appendProto(sb, request);
        } else if("GMM".equals(event.getOperation())) {
            sb.append("禁言群成员");
            WFCMessage.SetGroupManagerRequest request = parseProto(event.getData(), WFCMessage.SetGroupManagerRequest.newBuilder());
            appendProto(sb, request);
        } else if("GMAL".equals(event.getOperation())) {
            sb.append("解除群成员禁言");
            WFCMessage.SetGroupManagerRequest request = parseProto(event.getData(), WFCMessage.SetGroupManagerRequest.newBuilder());
            appendProto(sb, request);
        //好友/黑名单
        } else if("FAR".equals(event.getOperation())) {
            sb.append("发送好友请求");
            WFCMessage.AddFriendRequest request = parseProto(event.getData(), WFCMessage.AddFriendRequest.newBuilder());
            appendProto(sb, request);
        } else if("FHR".equals(event.getOperation())) {
            sb.append("处理好友请求");
            WFCMessage.HandleFriendRequest request = parseProto(event.getData(), WFCMessage.HandleFriendRequest.newBuilder());
            appendProto(sb, request);
        } else if("FES".equals(event.getOperation())) {
            sb.append("修改好友附加信息");
            WFCMessage.StringPair request = parseProto(event.getData(), WFCMessage.StringPair.newBuilder());
            appendProto(sb, request);
        } else if("FDL".equals(event.getOperation())) {
            sb.append("删除好友");
            WFCMessage.IDBuf request = parseProto(event.getData(), WFCMessage.IDBuf.newBuilder());
            appendProto(sb, request);
        } else if("BLU".equals(event.getOperation())) {
            sb.append("设置黑名单");
            WFCMessage.BlackUserRequest request = parseProto(event.getData(), WFCMessage.BlackUserRequest.newBuilder());
            appendProto(sb, request);
        } else if("FALS".equals(event.getOperation())) {
            sb.append("设置好友备注");
            WFCMessage.AddFriendRequest request = parseProto(event.getData(), WFCMessage.AddFriendRequest.newBuilder());
            appendProto(sb, request);
        //入群申请
        } else if("JGRA".equals(event.getOperation())) {
            sb.append("申请入群");
            //SDK里没有对应的消息类，直接打印原始data
            appendString(sb, event.getData());
        } else if("JGRH".equals(event.getOperation())) {
            sb.append("处理入群申请");
            //SDK里没有对应的消息类，直接打印原始data
            appendString(sb, event.getData());
        } else if("JGRC".equals(event.getOperation())) {
            sb.append("清空入群申请");
        //聊天室
        } else if("CRJ".equals(event.getOperation())) {
            sb.append("加入聊天室");
            WFCMessage.IDBuf request = parseProto(event.getData(), WFCMessage.IDBuf.newBuilder());
            appendProto(sb, request);
        } else if("CRQ".equals(event.getOperation())) {
            sb.append("退出聊天室");
            WFCMessage.IDBuf request = parseProto(event.getData(), WFCMessage.IDBuf.newBuilder());
            appendProto(sb, request);
        //频道
        } else if("CHC".equals(event.getOperation())) {
            sb.append("创建频道");
            WFCMessage.ChannelInfo request = parseProto(event.getData(), WFCMessage.ChannelInfo.newBuilder());
            appendProto(sb, request);
        } else if("CHMI".equals(event.getOperation())) {
            sb.append("修改频道信息");
            WFCMessage.ModifyChannelInfo request = parseProto(event.getData(), WFCMessage.ModifyChannelInfo.newBuilder());
            appendProto(sb, request);
        } else if("CHT".equals(event.getOperation())) {
            sb.append("转让频道");
            WFCMessage.TransferChannel request = parseProto(event.getData(), WFCMessage.TransferChannel.newBuilder());
            appendProto(sb, request);
        } else if("CHD".equals(event.getOperation())) {
            sb.append("销毁频道");
            WFCMessage.IDBuf request = parseProto(event.getData(), WFCMessage.IDBuf.newBuilder());
            appendProto(sb, request);
        } else if("CHL".equals(event.getOperation())) {
            sb.append("监听频道");
            WFCMessage.ListenChannel request = parseProto(event.getData(), WFCMessage.ListenChannel.newBuilder());
            appendProto(sb, request);
        //账号/客户端管理
        } else if("DESTROYUSER".equals(event.getOperation())) {
            sb.append("注销用户");
            WFCMessage.IDBuf request = parseProto(event.getData(), WFCMessage.IDBuf.newBuilder());
            appendProto(sb, request);
        } else if("KUC".equals(event.getOperation())) {
            sb.append("踢下线");
            appendString(sb, event.getData());
        } else if("KPCC".equals(event.getOperation())) {
            sb.append("踢下PC客户端");
            WFCMessage.IDBuf request = parseProto(event.getData(), WFCMessage.IDBuf.newBuilder());
            appendProto(sb, request);
        //文件
        } else if("DFR".equals(event.getOperation())) {
            sb.append("删除文件记录");
            WFCMessage.INT64Buf request = parseProto(event.getData(), WFCMessage.INT64Buf.newBuilder());
            appendProto(sb, request);
        //会议
        } else if("CONFC".equals(event.getOperation())) {
            sb.append("创建会议");
            //SDK里没有对应的消息类，直接打印原始data
            appendString(sb, event.getData());
        } else if("CONFD".equals(event.getOperation())) {
            sb.append("销毁会议");
            appendString(sb, event.getData());
        } else {
            //admin/robot/channel的HTTP接口，operation是API路径
            sb.append(event.getOperation());
            appendJson(sb, event.getData());
        }

        LOG.info(sb.toString());
        return "";
    }

    /**
     * protobuf报错信息里的未知字段，例如：Message type "Message" has no field named "from_id".
     */
    private static final Pattern UNKNOWN_FIELD_PATTERN = Pattern.compile("has no field named \"([^\"]+)\"");

    /**
     * 还原协议：data是protobuf文本，反序列化成对应的消息对象；data为空或格式不对返回null。
     * <p>
     * IM服务的协议可能比SDK新（比如Message多一个from_id），TextFormat遇到不认识的字段会直接抛异常。
     * 这里把SDK不认识的标量字段去掉后重试，保证旧SDK也能解析新服务的日志。
     */
    @SuppressWarnings("unchecked")
    private static <M extends Message> M parseProto(String data, Message.Builder builder) {
        if(data == null || data.isEmpty()) {
            return null;
        }
        String remaining = data;
        for (int i = 0; i < 8; i++) {
            builder.clear();
            try {
                TextFormat.merge(remaining, builder);
                return (M) builder.build();
            } catch (Exception e) {
                String message = e.getMessage() == null ? "" : e.getMessage();
                Matcher matcher = UNKNOWN_FIELD_PATTERN.matcher(message);
                if(!matcher.find()) {
                    LOG.debug("opLog parse {} data failure: {}", builder.getDescriptorForType().getName(), message);
                    return null;
                }
                String fieldName = matcher.group(1);
                String cleaned = removeField(remaining, fieldName);
                if(cleaned.equals(remaining)) {
                    LOG.debug("opLog parse {} data failure: {}", builder.getDescriptorForType().getName(), message);
                    return null;
                }
                LOG.debug("opLog parse {} ignore unknown field {}", builder.getDescriptorForType().getName(), fieldName);
                remaining = cleaned;
            }
        }
        return null;
    }

    /**
     * 去掉文本格式里的标量字段（field: value）。消息类型的字段是"field {"，这种没处理，
     * 遇到SDK缺整个消息字段时会解析失败，不会误删数据。
     */
    private static String removeField(String data, String fieldName) {
        return data.replaceAll("(?m)^[ \\t]*" + Pattern.quote(fieldName) + "[ \\t]*:.*$(\\r?\\n)?", "");
    }

    /**
     * 打印：把还原出来的消息对象转成可读摘要，只输出有值的字段，bytes和嵌套过深的字段跳过。
     */
    private static void appendProto(StringBuffer sb, Message message) {
        if(message == null) {
            return;
        }
        String summary = describeProto(message, 2);
        if(!summary.isEmpty()) {
            sb.append("（").append(truncateSummary(summary)).append("）");
        }
    }

    private static String describeProto(Message message, int depth) {
        StringBuilder summary = new StringBuilder();
        for (Descriptors.FieldDescriptor field : message.getDescriptorForType().getFields()) {
            if(field.getJavaType() == Descriptors.FieldDescriptor.JavaType.BYTE_STRING) {
                continue;
            }
            Object value = message.getField(field);
            if(field.isRepeated() ? ((List<?>) value).isEmpty() : !message.hasField(field)) {
                continue;
            }
            if(summary.length() > 0) {
                summary.append(", ");
            }
            summary.append(field.getName()).append("=");
            if(field.getJavaType() == Descriptors.FieldDescriptor.JavaType.MESSAGE) {
                if(depth <= 0) {
                    summary.append("...");
                } else if(field.isRepeated()) {
                    summary.append("[");
                    List<?> values = (List<?>) value;
                    for (int i = 0; i < values.size(); i++) {
                        if(i > 0) {
                            summary.append(", ");
                        }
                        summary.append("{").append(describeProto((Message) values.get(i), depth - 1)).append("}");
                    }
                    summary.append("]");
                } else {
                    summary.append("{").append(describeProto((Message) value, depth - 1)).append("}");
                }
            } else {
                summary.append(value);
            }
        }
        return summary.toString();
    }

    /**
     * HTTP接口的data是JSON请求体，解析后输出关键字段；如果是发消息接口，再把conv/payload转成对象。
     */
    private static void appendJson(StringBuffer sb, String data) {
        if(data == null || data.isEmpty() || !data.trim().startsWith("{")) {
            return;
        }
        try {
            JsonObject json = JsonParser.parseString(data).getAsJsonObject();
            if(json.has("conv") && json.get("conv").isJsonObject()) {
                Conversation conversation = gson.fromJson(json.get("conv"), Conversation.class);
                sb.append("，会话：").append(conversation.getType()).append("/").append(conversation.getTarget());
            }
            if(json.has("payload") && json.get("payload").isJsonObject()) {
                MessagePayload payload = gson.fromJson(json.get("payload"), MessagePayload.class);
                sb.append("，消息类型：").append(payload.getType());
                if(payload.getSearchableContent() != null) {
                    sb.append("，内容：").append(payload.getSearchableContent());
                }
            }
            String summary = describeJson(json);
            if(!summary.isEmpty()) {
                sb.append("（").append(truncateSummary(summary)).append("）");
            }
        } catch (Exception e) {
            LOG.debug("opLog parse json data failure: {}", e.getMessage());
        }
    }

    private static String describeJson(JsonObject json) {
        StringBuilder summary = new StringBuilder();
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            JsonElement value = entry.getValue();
            if(value == null || value.isJsonNull() || value.isJsonObject() || value.isJsonArray()) {
                continue;
            }
            if(summary.length() > 0) {
                summary.append(", ");
            }
            summary.append(entry.getKey()).append("=").append(value.getAsString());
        }
        return summary.toString();
    }

    private static void appendString(StringBuffer sb, String data) {
        if(data != null && !data.isEmpty()) {
            sb.append("（").append(truncateSummary(data)).append("）");
        }
    }

    private static String truncateSummary(String summary) {
        return summary.length() > 512 ? summary.substring(0, 512) + "..." : summary;
    }

    @PostMapping(value = "/im_event/conference/create")
    public Object onConferenceCreated(@RequestBody ConferenceCreateEvent event) {
        LOG.info("conference created:{}", event);
        return "ok";
    }

    @PostMapping(value = "/im_event/conference/destroy")
    public Object onConferenceDestroyed(@RequestBody ConferenceDestroyEvent event) {
        LOG.info("conference destroyed:{}", event);
        return "ok";
    }

    @PostMapping(value = "/im_event/conference/member_join")
    public Object onConferenceMemberJoined(@RequestBody ConferenceJoinEvent event) {
        LOG.info("conference member joined:{}", event);
        return "ok";
    }

    @PostMapping(value = "/im_event/conference/member_leave")
    public Object onConferenceMemberLeaved(@RequestBody ConferenceLeaveEvent event) {
        LOG.info("conference member leaved:{}", event);
        return "ok";
    }

    @PostMapping(value = "/im_event/conference/member_publish")
    public Object onConferenceMemberPublished(@RequestBody ConferencePublishEvent event) {
        LOG.info("conference member published:{}", event);
        return "ok";
    }

    @PostMapping(value = "/im_event/conference/member_unpublish")
    public Object onConferenceMemberUnpublished(@RequestBody ConferenceUnpublishEvent event) {
        LOG.info("conference member unpublished:{}", event);
        return "ok";
    }

    /*
    会议成员统一事件回调，对应 IM 配置 conference.member_event_callback。
    eventName/eventType/roomType 可用于区分事件类型和会议/通话。
     */
    @PostMapping(value = "/im_event/conference/member_event")
    public Object onConferenceMemberEvent(@RequestBody PojoConferenceMemberEvent event) {
        LOG.info("conference member event room:{} roomType:{} user:{} type:{} data:{}",
            event.roomId, event.roomType, event.userId, event.eventName, event.data);
        return "ok";
    }

    /*
    会议成员快照回调示例，对应 PojoConferenceMember。
     */
    @PostMapping(value = "/im_event/conference/member_snapshot")
    public Object onConferenceMemberSnapshot(@RequestBody PojoConferenceMember member) {
        LOG.info("conference member snapshot room:{} roomType:{} user:{} online:{} publishing:{}",
            member.roomId, member.roomType, member.userId, member.online, member.publishing);
        return "ok";
    }

    @PostMapping(value = "/im_event/moments_feed")
    public Object onMomentsFeed(@RequestBody FeedPojo event) {
        LOG.info("feed posted:{}, {}, {}", event.sender, event.feedId, event.text);
        return "ok";
    }

    @PostMapping(value = "/im_event/moments_feed_recall")
    public Object onMomentsFeedRecall(@RequestBody IdPojo event) {
        LOG.info("recall feed:{}", event.id);
        return "ok";
    }

    @PostMapping(value = "/im_event/moments_comment")
    public Object onMomentsComment(@RequestBody CommentPojo event) {
        LOG.info("feed posted:{}, {}, {}, {}", event.sender, event.commentId, event.feedId, event.text);
        return "ok";
    }

    @PostMapping(value = "/im_event/moments_comment_recall")
    public Object onMomentsCommentRecall(@RequestBody IdPojo event) {
        LOG.info("recall comment:{},{}", event.id, event.id2);
        return "ok";
    }
}
