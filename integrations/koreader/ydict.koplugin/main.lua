local Device = require("device")
local InfoMessage = require("ui/widget/infomessage")
local UIManager = require("ui/uimanager")
local WidgetContainer = require("ui/widget/container/widgetcontainer")

local Ydict = WidgetContainer:extend{ name = "ydict" }

local function encode(text)
    return (text:gsub("[^A-Za-z0-9_.~-]", function(char)
        return string.format("%%%02X", string.byte(char))
    end))
end

local function trim(text)
    return text:match("^%s*(.-)%s*$")
end

local function engineContext(document, selection, word)
    if type(selection.pos0) ~= "string" or type(selection.pos1) ~= "string"
        or not document.extendXPointersToSentenceSegment then return end
    local sentence = document:extendXPointersToSentenceSegment(selection.pos0, selection.pos1)
    if not sentence or not sentence.text or not sentence.pos0 or not sentence.pos1 then return end
    local before = sentence.pos0 ~= selection.pos0
        and document:getTextFromXPointers(sentence.pos0, selection.pos0, false) or ""
    local after = sentence.pos1 ~= selection.pos1
        and document:getTextFromXPointers(selection.pos1, sentence.pos1, false) or ""
    local from = 1
    while true do
        local first, last = sentence.text:find(word, from, true)
        if not first then return end
        local prefix = sentence.text:sub(1, first - 1)
        local suffix = sentence.text:sub(last + 1)
        if trim(prefix) == trim(before) and trim(suffix) == trim(after) then
            local _, offset = prefix:gsub("[^\128-\191]", "")
            return sentence.text, offset
        end
        from = first + 1
    end
end

local boundaries = {"。", "！", "？", "!", "?", "\n"}

local function nearbyText(document, point, step, before)
    local endpoint = point
    for _ = 1, 160 do
        local next_point = step(document, endpoint)
        if not next_point or next_point == endpoint then break end
        endpoint = next_point
    end
    if endpoint == point then return "" end
    if before then return document:getTextFromXPointers(endpoint, point, false) or "" end
    return document:getTextFromXPointers(point, endpoint, false) or ""
end

local function context(document, selection, word)
    if type(selection.pos0) ~= "string" or type(selection.pos1) ~= "string" then return end
    local sentence, offset = engineContext(document, selection, word)
    if sentence then return sentence, offset end
    if not document.getPrevVisibleChar or not document.getNextVisibleChar then return end

    -- Some crengine versions do not recognize Japanese sentence endings here.
    local before = nearbyText(document, selection.pos0, document.getPrevVisibleChar, true)
    local after = nearbyText(document, selection.pos1, document.getNextVisibleChar, false)
    local start, finish = 1, #after
    for _, symbol in ipairs(boundaries) do
        local from = 1
        while true do
            local _, last = before:find(symbol, from, true)
            if not last then break end
            start = math.max(start, last + 1)
            from = last + 1
        end
        local _, last = after:find(symbol, 1, true)
        if last then finish = math.min(finish, last) end
    end
    local prefix = before:sub(start):gsub("^%s+", "")
    local suffix = after:sub(1, finish):gsub("%s+$", "")
    local _, count = prefix:gsub("[^\128-\191]", "")
    if prefix == "" and suffix == "" then return end
    return prefix .. word .. suffix, count
end

function Ydict:init()
    if not Device:isAndroid() or not self.ui.highlight then return end
    self.ui.highlight:addToHighlightDialog("06_ydict", function(highlight)
        return {
            text = "Ydict",
            enabled = highlight.selected_text ~= nil
                and (highlight.selected_text.text or ""):match("%S") ~= nil,
            callback = function()
                local selection = highlight.selected_text
                if not selection then return end
                local word = trim(selection.text or "")
                if word == "" then return end
                local ok, sentence, offset = pcall(context, self.ui.document, selection, word)
                local link = "yomudict://lookup?word=" .. encode(word)
                if ok and sentence and #sentence <= 12000 then
                    link = link .. "&sentence=" .. encode(sentence) .. "&offset=" .. offset
                end
                highlight:onClose()
                local opened, result = pcall(Device.openLink, Device, link)
                if not opened or result == false then
                    UIManager:show(InfoMessage:new{ text = "Could not open yomudict." })
                end
            end,
        }
    end)
end

return Ydict
